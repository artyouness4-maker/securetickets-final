# SecureTickets

Application de gestion de tickets où un utilisateur ne peut jamais accéder aux tickets d'un autre.
Projet d'apprentissage AppSec / DevSecOps.

**Stack :** Java 21, Spring Boot 4, Spring Security, PostgreSQL, JavaScript, Docker, GitHub Actions, Google Cloud.

## Lancer en local (Windows, PowerShell)

Prérequis : Java 21 et Docker Desktop démarré.

```powershell
copy .env.example .env          # puis changer les valeurs dans .env
docker compose up -d            # démarre PostgreSQL
.\mvnw.cmd spring-boot:run      # démarre l'application
```

Ouvrir http://localhost:8080. Le compte admin est celui de `.env`.

Tout dans Docker (arrêter d'abord l'application avec Ctrl+C) : `docker compose --profile app up --build`

## Tests

```powershell
.\mvnw.cmd clean test
```

Docker doit tourner : les tests démarrent leur propre PostgreSQL jetable.

## Sécurité

| Risque | Protection | Où |
|---|---|---|
| Accès aux tickets d'autrui (IDOR) | Filtre par propriétaire dans la requête SQL, réponse 404, tentative tracée | `TicketService.findAccessible` |
| Élévation de privilèges | Rôles vérifiés par URL et par méthode, rôle jamais lu à l'inscription | `SecurityConfig`, `@PreAuthorize` |
| Vol de mots de passe | BCrypt, coût 12 | `UserService` |
| Force brute | 5 échecs par compte et IP, 30 par IP, sur 15 minutes | `LoginAttemptService` |
| CSRF | Jeton obligatoire sur chaque écriture, cookie SameSite | `SecurityConfig` |
| XSS | `textContent` et Content-Security-Policy | `app.js`, `SecurityConfig` |
| Injection SQL | Requêtes paramétrées par JPA | `TicketRepository` |
| Fuite de secrets | `.env` ignoré, Secret Manager, scan Trivy | `.gitignore`, CI |
| Dépendances vulnérables | Trivy et Dependabot | `.github` |

## Limites connues

- L'inscription indique si un email est déjà utilisé (il faudrait une vérification par email), et n'est pas limitée en nombre.
- Sessions et compteurs sont en mémoire : une seule instance. Pour en avoir plusieurs, il faudrait Redis.
- Pas de double authentification, ni de réinitialisation de mot de passe.
- En production, l'application utilise le même compte SQL pour migrer et pour fonctionner.

## Déployer sur Google Cloud

> Cloud SQL est **facturé en continu**. Créez une alerte de budget avant de commencer.

1. Pousser le projet sur GitHub et vérifier que la CI est verte.
2. Dans [Cloud Shell](https://shell.cloud.google.com), cloner le dépôt puis lancer
   `bash gcp/setup.sh ID_PROJET compte/depot email-admin`.
3. Ajouter dans GitHub les trois variables affichées à la fin.
4. Onglet Actions, **Deploiement Cloud Run**, Run workflow.
5. Rendre le site public (une seule fois, dans Cloud Shell) :

```bash
gcloud run services add-iam-policy-binding securetickets --region europe-west9 \
  --member=allUsers --role=roles/run.invoker
```

**Tout supprimer :** `gcloud run services delete securetickets --region europe-west9` puis
`gcloud sql instances delete securetickets-db`. La base et ses données sont perdues.
