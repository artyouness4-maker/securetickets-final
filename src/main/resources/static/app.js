'use strict';

const $ = (id) => document.getElementById(id);
const STATUS = { OPEN: 'Ouvert', IN_PROGRESS: 'En cours', RESOLVED: 'Résolu', CLOSED: 'Fermé' };
const PRIORITY = { LOW: 'basse', MEDIUM: 'moyenne', HIGH: 'haute' };

let me = null;
let page = 0;
let ticketId = null;
let registering = false;

// ---------- Appels à l'API ----------

function csrfToken() {
  const cookie = document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='));
  return cookie ? decodeURIComponent(cookie.split('=')[1]) : '';
}

/** body : un objet (envoyé en JSON) ou un URLSearchParams (envoyé comme un formulaire). */
async function api(method, url, body) {
  const headers = {};
  // Preuve que la requête vient de notre page : un autre site ne peut pas lire ce cookie
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = csrfToken();
  if (body && !(body instanceof URLSearchParams)) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(body);
  }
  const response = await fetch(url, { method, headers, body });
  const text = await response.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { /* réponse sans JSON */ }
  if (!response.ok) {
    const error = new Error(errorText(response.status, data));
    error.status = response.status;
    throw error;
  }
  return data;
}

function errorText(status, data) {
  if (data?.errors) return Object.entries(data.errors).map(([k, v]) => `${k} : ${v}`).join(', ');
  if (data?.detail) return data.detail;
  if (status === 401) return 'Connexion requise ou identifiants incorrects.';
  if (status === 403) return 'Action non autorisée.';
  if (status === 429) return 'Trop de tentatives. Réessayez dans 15 minutes.';
  return 'Une erreur est survenue. Réessayez.';
}

// ---------- Affichage ----------

/** textContent et non innerHTML : un ticket contenant du HTML s'affiche comme du texte (anti-XSS). */
function el(tag, text, className) {
  const node = document.createElement(tag);
  if (text) node.textContent = text;
  if (className) node.className = className;
  return node;
}

function show(view) {
  for (const section of document.querySelectorAll('main > section')) section.hidden = section.id !== view;
  $('nav').hidden = !me;
  $('nav-admin').hidden = me?.role !== 'ADMIN';
  $('whoami').textContent = me ? `${me.email} (${me.role})` : '';
}

function notify(text, isError = false) {
  $('message').textContent = text;
  $('message').className = isError ? 'error' : '';
  $('message').hidden = !text;
}

/** Exécute une action, affiche son erreur, et revient à la connexion si la session a expiré. */
async function run(action) {
  notify('');
  try {
    await action();
  } catch (error) {
    if (error.status === 401 && me) {
      me = null;
      show('view-auth');
      notify('Votre session a expiré. Reconnectez-vous.', true);
    } else {
      notify(error.message, true);
    }
  }
}

function onSubmit(id, handler) {
  $(id).addEventListener('submit', async (event) => {
    event.preventDefault();
    const form = event.target;
    const button = form.querySelector('button');
    button.disabled = true;
    await run(() => handler(form));
    button.disabled = false;
  });
}

const date = (iso) => new Date(iso).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' });
const isStaff = () => me.role !== 'USER';

// ---------- Connexion ----------

function setRegistering(value) {
  registering = value;
  $('auth-title').textContent = value ? 'Créer un compte' : 'Connexion';
  $('auth-submit').textContent = value ? 'Créer le compte' : 'Se connecter';
  $('auth-switch').textContent = value ? 'J’ai déjà un compte' : 'Créer un compte';
  $('password-hint').hidden = !value;
  $('auth-form').password.autocomplete = value ? 'new-password' : 'current-password';
}

$('auth-switch').addEventListener('click', () => { notify(''); setRegistering(!registering); });

onSubmit('auth-form', async (form) => {
  const email = form.email.value;
  const password = form.password.value;
  if (registering) await api('POST', '/api/auth/register', { email, password });
  await api('POST', '/api/auth/login', new URLSearchParams({ username: email, password }));
  form.reset();
  setRegistering(false);
  me = await api('GET', '/api/auth/me');
  await openTickets(0);
});

$('logout').addEventListener('click', () => run(async () => {
  await api('POST', '/api/auth/logout');
  location.reload();
}));

// ---------- Tickets ----------

async function openTickets(number) {
  const result = await api('GET', `/api/tickets?page=${number}`);
  page = result.page;
  $('tickets-title').textContent = isStaff() ? 'Tous les tickets' : 'Mes tickets';
  $('ticket-list').replaceChildren(...result.items.map((ticket) => {
    const button = el('button', '', 'ticket');
    button.type = 'button';
    button.append(el('strong', ticket.title), el('p',
      `${STATUS[ticket.status]}, priorité ${PRIORITY[ticket.priority]}, ${ticket.owner}, ${date(ticket.createdAt)}`, 'meta'));
    button.addEventListener('click', () => run(() => openTicket(ticket.id)));
    const item = el('li');
    item.append(button);
    return item;
  }));
  if (!result.items.length) $('ticket-list').append(el('li', 'Aucun ticket pour le moment.', 'hint'));
  $('page-info').textContent = `Page ${page + 1} sur ${Math.max(result.totalPages, 1)}`;
  $('prev').disabled = page === 0;
  $('next').disabled = page + 1 >= result.totalPages;
  show('view-tickets');
}

$('nav-tickets').addEventListener('click', () => run(() => openTickets(0)));
$('back').addEventListener('click', () => run(() => openTickets(page)));
$('prev').addEventListener('click', () => run(() => openTickets(page - 1)));
$('next').addEventListener('click', () => run(() => openTickets(page + 1)));

onSubmit('ticket-form', async (form) => {
  const ticket = await api('POST', '/api/tickets', {
    title: form.elements.title.value,
    description: form.elements.description.value,
    priority: form.elements.priority.value,
  });
  form.reset();
  form.closest('details').open = false;
  await openTicket(ticket.id);
});

async function openTicket(id) {
  const [ticket, comments] = await Promise.all([
    api('GET', `/api/tickets/${id}`),
    api('GET', `/api/tickets/${id}/comments`),
  ]);
  ticketId = id;
  $('t-title').textContent = ticket.title;
  $('t-meta').textContent = `${STATUS[ticket.status]}, priorité ${PRIORITY[ticket.priority]}, créé par ${ticket.owner}`
    + `, ${ticket.assignee ? `pris en charge par ${ticket.assignee}` : 'non assigné'}`;
  $('t-description').textContent = ticket.description;

  $('comment-list').replaceChildren(...comments.map((comment) => {
    const item = el('li', '', comment.internal ? 'internal' : '');
    item.append(el('p', `${comment.author}, ${date(comment.createdAt)}${comment.internal ? ', note interne' : ''}`, 'meta'),
      el('p', comment.body, 'text'));
    return item;
  }));
  if (!comments.length) $('comment-list').append(el('li', 'Aucun commentaire.', 'hint'));

  // Cacher un bouton est du confort, pas de la sécurité : le serveur vérifie tout de son côté
  const closed = ticket.status === 'CLOSED';
  $('comment-form').hidden = closed;
  $('internal-label').hidden = !isStaff();
  const actions = [];
  const add = (label, method, path, body) => {
    const button = el('button', label);
    button.type = 'button';
    button.addEventListener('click', () => run(async () => {
      await api(method, `/api/tickets/${id}/${path}`, body);
      await openTicket(id);
    }));
    actions.push(button);
  };
  if (!closed && isStaff()) {
    if (ticket.assignee !== me.email) add('M’assigner', 'POST', 'assign');
    if (ticket.status !== 'IN_PROGRESS') add('Mettre en cours', 'PATCH', 'status', { status: 'IN_PROGRESS' });
    if (ticket.status !== 'RESOLVED') add('Marquer résolu', 'PATCH', 'status', { status: 'RESOLVED' });
  }
  if (!closed) add('Fermer définitivement', 'POST', 'close');
  $('t-actions').replaceChildren(...actions);
  show('view-ticket');
}

onSubmit('comment-form', async (form) => {
  await api('POST', `/api/tickets/${ticketId}/comments`, {
    body: form.elements.body.value,
    internal: form.elements.internal.checked,
  });
  form.reset();
  await openTicket(ticketId);
});

// ---------- Administration ----------

async function openAdmin() {
  const [users, audit] = await Promise.all([api('GET', '/api/admin/users'), api('GET', '/api/admin/audit')]);
  $('user-list').replaceChildren(...users.items.map((user) => {
    const item = el('li', '', 'user');
    const select = el('select');
    select.setAttribute('aria-label', `Rôle de ${user.email}`);
    for (const role of ['USER', 'AGENT', 'ADMIN']) select.append(new Option(role, role, false, role === user.role));
    select.disabled = user.id === me.id;
    select.addEventListener('change', () => run(async () => {
      try {
        await api('PATCH', `/api/admin/users/${user.id}/role`, { role: select.value });
      } finally {
        await openAdmin();
      }
      notify(`Rôle de ${user.email} modifié. Ses sessions ont été fermées.`);
    }));
    item.append(el('span', user.email), select);
    return item;
  }));
  $('audit-list').replaceChildren(...audit.map((log) => {
    const row = el('tr');
    row.append(el('td', date(log.createdAt)), el('td', log.action), el('td', log.actor), el('td', log.target));
    return row;
  }));
  show('view-admin');
}

$('nav-admin').addEventListener('click', () => run(openAdmin));

// ---------- Démarrage ----------

(async () => {
  try {
    me = await api('GET', '/api/auth/me');
  } catch {
    show('view-auth'); // pas encore connecté
    return;
  }
  await run(() => openTickets(0));
})();
