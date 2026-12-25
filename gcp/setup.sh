#!/usr/bin/env bash
# A executer UNE fois dans Google Cloud Shell :
#   bash gcp/setup.sh ID_DU_PROJET compte-github/nom-du-depot email-admin
# ATTENTION : Cloud SQL est facture en continu, meme sans visiteur. Voir "Tout supprimer" dans le README.
set -euo pipefail

PROJECT=${1:?ID du projet Google Cloud}
REPO=${2:?depot GitHub, ex. moi/securetickets}
ADMIN_EMAIL=${3:?email du premier administrateur}
REGION=europe-west9 # Paris

gcloud config set project "$PROJECT"
NUMBER=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')
RUNTIME="securetickets-run@$PROJECT.iam.gserviceaccount.com"
DEPLOYER="github-deployer@$PROJECT.iam.gserviceaccount.com"

echo "== APIs"
gcloud services enable run.googleapis.com sqladmin.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com iamcredentials.googleapis.com sts.googleapis.com

echo "== Registre d'images"
gcloud artifacts repositories create securetickets --repository-format=docker --location="$REGION"

echo "== Secrets"
DB_PASSWORD=$(openssl rand -hex 24)
ADMIN_PASSWORD=$(openssl rand -hex 12)
printf %s "$DB_PASSWORD"    | gcloud secrets create db-password --data-file=-
printf %s "$ADMIN_EMAIL"    | gcloud secrets create admin-email --data-file=-
printf %s "$ADMIN_PASSWORD" | gcloud secrets create admin-password --data-file=-

echo "== Base de donnees (plusieurs minutes)"
gcloud sql instances create securetickets-db --database-version=POSTGRES_17 --edition=enterprise \
  --tier=db-f1-micro --region="$REGION"
gcloud sql databases create securetickets --instance=securetickets-db
gcloud sql users create tickets --instance=securetickets-db --password="$DB_PASSWORD"

echo "== Compte de l'application : la base et ses 3 secrets, rien d'autre"
gcloud iam service-accounts create securetickets-run
sleep 10
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$RUNTIME" \
  --role=roles/cloudsql.client --condition=None --quiet >/dev/null
for SECRET in db-password admin-email admin-password; do
  gcloud secrets add-iam-policy-binding "$SECRET" --member="serviceAccount:$RUNTIME" \
    --role=roles/secretmanager.secretAccessor --quiet >/dev/null
done

echo "== Compte de deploiement utilise par GitHub, sans cle"
gcloud iam service-accounts create github-deployer
sleep 10
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$DEPLOYER" \
  --role=roles/run.developer --condition=None --quiet >/dev/null
gcloud artifacts repositories add-iam-policy-binding securetickets --location="$REGION" \
  --member="serviceAccount:$DEPLOYER" --role=roles/artifactregistry.writer --quiet >/dev/null
gcloud iam service-accounts add-iam-policy-binding "$RUNTIME" --member="serviceAccount:$DEPLOYER" \
  --role=roles/iam.serviceAccountUser --quiet >/dev/null

gcloud iam workload-identity-pools create github --location=global
# Seule la branche main de CE depot peut obtenir un jeton
gcloud iam workload-identity-pools providers create-oidc github --location=global \
  --workload-identity-pool=github --issuer-uri=https://token.actions.githubusercontent.com \
  --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository" \
  --attribute-condition="assertion.repository=='$REPO' && assertion.ref=='refs/heads/main'"
gcloud iam service-accounts add-iam-policy-binding "$DEPLOYER" --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$NUMBER/locations/global/workloadIdentityPools/github/attribute.repository/$REPO" \
  --quiet >/dev/null

cat <<FIN

Termine. Dans GitHub : Settings > Secrets and variables > Actions > Variables, ajoutez :
  GCP_PROJECT      = $PROJECT
  GCP_REGION       = $REGION
  GCP_WIF_PROVIDER = projects/$NUMBER/locations/global/workloadIdentityPools/github/providers/github

Mot de passe admin : gcloud secrets versions access latest --secret=admin-password
FIN
