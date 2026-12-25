# Comprendre et expliquer SecureTickets

Lis une partie, ouvre les fichiers cités, puis explique-les à voix haute sans regarder.

## 1. Le pitch (30 secondes)

« C'est une application de tickets de support. Le risque principal est qu'un utilisateur lise le ticket
d'un autre en changeant l'identifiant dans l'URL : une faille IDOR. J'ai placé ce contrôle dans un point
unique du serveur, je l'ai couvert par des tests automatiques, et ces tests tournent à chaque push. »

## 2. Le trajet d'une requête

Bob demande `GET /api/tickets/123`, qui appartient à Alice :

1. **Filtres de Spring Security** (`SecurityConfig`) : la session est-elle valide ? Non : 401.
2. **Contrôleur** (`TicketController`) : lit l'identifiant et l'utilisateur connecté.
3. **Service** (`TicketService.findAccessible`) : décide si Bob a accès.
4. **Repository** (`TicketRepository`) : `WHERE id = 123 AND owner_id = Bob`. Aucun résultat.
5. Le service trace la tentative et renvoie **404**.

Pourquoi trois couches ? Le contrôleur parle HTTP, le service contient les règles, le repository parle SQL.
Une règle placée dans le service s'applique quel que soit le chemin qui y mène.

## 3. Le cœur : `findAccessible`

```java
Optional<Ticket> ticket = user.isStaff()
        ? tickets.findById(id)
        : tickets.findByIdAndOwnerId(id, user.id());
```

- `user` vient de la **session**, jamais du JSON. Sinon Bob écrirait simplement l'identifiant d'Alice.
- Lire, commenter, fermer : toutes les méthodes passent par là. Un seul endroit à relire et à tester.
- **404 et non 403** : un 403 confirmerait que le ticket existe.
- Les identifiants sont des UUID, difficiles à deviner. Mais c'est un bonus : un identifiant peut fuiter,
  donc **le contrôle d'accès reste indispensable**.

## 4. L'authentification

- **Inscription** (`UserService.create`) : le mot de passe est haché avec BCrypt. Hacher n'est pas chiffrer :
  il n'existe pas d'opération inverse. BCrypt est lent exprès et ajoute un sel, donc deux mots de passe
  identiques donnent deux hachés différents.
- **Connexion** : Spring appelle `loadUserByUsername`, compare les hachés et crée une session.
  Le navigateur reçoit un cookie `JSESSIONID`, illisible en JavaScript (`HttpOnly`).
- **Force brute** (`LoginAttemptService`) : 429 après 5 échecs. On compte par compte **et** par IP, car bloquer
  le compte partout permettrait à un attaquant d'empêcher Alice de se connecter.
- **Session ou JWT ?** Ici un seul serveur et un navigateur : la session est plus simple et se révoque
  immédiatement. Un JWT reste valable jusqu'à son expiration, sauf mécanisme supplémentaire.

## 5. Les rôles

| | USER | AGENT | ADMIN |
|---|---|---|---|
| Ses propres tickets | oui | oui | oui |
| Tous les tickets, statut, notes internes | non | oui | oui |
| Rôles et journal de sécurité | non | non | oui |

- `RegisterRequest` n'a pas de champ `role` : envoyer `"role":"ADMIN"` est ignoré (**mass assignment**).
- Le premier admin vient de `AdminBootstrap`, avec les valeurs de `.env`.
- Piège traité : le rôle est gardé en session. Sans `expireNow()`, un agent rétrogradé garderait ses droits
  jusqu'à sa déconnexion.

## 6. CSRF et XSS

- **CSRF** : un site piégé fait envoyer une requête par ton navigateur, qui joint tes cookies tout seul.
  Parade : un jeton que notre JavaScript lit dans un cookie et renvoie dans un en-tête.
  L'autre site ne peut pas lire ce cookie.
- **XSS** : quelqu'un écrit `<script>` dans un ticket. Parades : `textContent` affiche du texte et jamais du HTML,
  et la CSP interdit tout script qui ne vient pas de notre serveur.

## 7. La base de données

- **Flyway** exécute `V1__init.sql`. Ne modifie jamais une migration déjà appliquée : crée `V2__...sql`.
- **JPA** relie les classes aux tables et utilise des requêtes paramétrées, d'où l'absence d'injection SQL.
- **`@Version`** : si deux agents modifient le même ticket, le second reçoit une erreur 409.
- **DTO** (`TicketDtos`) : on ne renvoie jamais une entité utilisateur, qui contient le haché.

## 8. Le journal de sécurité

`AuditService` enregistre connexions, échecs, accès refusés et changements de rôle.
`REQUIRES_NEW` conserve la trace même si l'opération est annulée. Les retours à la ligne sont retirés pour
empêcher l'injection de fausses lignes de log.
**Lien avec ton stage Wazuh :** plusieurs `TICKET_ACCESS_DENIED` du même auteur en peu de temps feraient une
bonne règle d'alerte.

## 9. Les tests

`SecureticketsApplicationTests` joue l'attaquant : Bob contre Alice, inscription en admin, force brute,
absence de jeton CSRF. Testcontainers démarre un vrai PostgreSQL, donc on teste les vraies requêtes.

## 10. Docker, CI/CD, cloud

- **Dockerfile** en deux étapes : l'image finale n'a ni Maven ni code source, et ne tourne pas en root.
- **CI** : tests, CodeQL (**SAST**, analyse du code), Trivy (**SCA** pour les dépendances, secrets, image).
- **Actions épinglées par SHA** : en mars 2026, des tags de l'action Trivy ont été détournés vers du code
  malveillant. Un SHA désigne toujours le même code.
- **Workload Identity Federation** : GitHub obtient un jeton Google temporaire. Aucune clé à voler.
- **Moindre privilège** : le compte de l'application n'accède qu'à la base et à ses trois secrets.

## 11. Questions probables

1. Montre-moi où tu empêches l'IDOR. Que se passe-t-il si un développeur oublie ce contrôle ?
2. Pourquoi 404 et pas 403 ? Quelle différence entre 401 et 403 ?
3. Cacher un bouton dans l'interface, est-ce de la sécurité ?
4. Pourquoi BCrypt plutôt que SHA-256 ?
5. Pourquoi des sessions plutôt que des JWT ?
6. Quelle différence entre CSRF et XSS ?
7. Quelle différence entre SAST et SCA ?
8. Quelles sont les limites de ton projet ? (section « Limites connues » du README)

## 12. Exercices pour te l'approprier

1. **Casse-le.** Dans `findAccessible`, remplace `findByIdAndOwnerId(id, user.id())` par `findById(id)`.
   Lance les tests, regarde lesquels échouent, puis remets le code. C'est la meilleure démo en entretien.
2. **Attaque-le.** Crée deux comptes dans deux navigateurs et essaie de lire le ticket de l'autre avec `F12`.
   Retrouve ta tentative dans le journal admin.
3. **Étends-le.** Permets au propriétaire de modifier son titre tant que le ticket est ouvert, avec son test
   d'isolation. Fais celui-ci sans aide.
