#!/usr/bin/env bash
# Procédure de déploiement reproductible ASPEN Identity Service
# (ASP-ID-INC-20-031..036, WP-ID-077).
#
# Usage :
#   ./scripts/deploy.sh <image-tag> [base-url]
#
# Variables d'environnement :
#   DEPLOY_TARGET   staging | prod   (défaut : staging)
#   DEPLOY_CONFIRM  requis = "I_UNDERSTAND" pour DEPLOY_TARGET=prod (INC-20-036)
#   SMOKE_BASE_URL  URL cible des smoke tests (défaut : http://localhost:8080)
#
# Ce script NE déploie pas lui-même (pas d'orchestrateur imposé) : il formalise les
# contrôles explicites — versionnage, migrations Flyway, smoke tests, rollback.
set -euo pipefail

IMAGE_TAG="${1:?Usage: ./scripts/deploy.sh <image-tag> [base-url]}"
BASE_URL="${2:-${SMOKE_BASE_URL:-http://localhost:8080}}"
DEPLOY_TARGET="${DEPLOY_TARGET:-staging}"
IMAGE="aspen-identity-service:${IMAGE_TAG}"

echo "== Déploiement Identity Service =="
echo "Image   : $IMAGE"
echo "Cible   : $DEPLOY_TARGET"
echo "URL     : $BASE_URL"

# --- INC-20-036 : validation explicite obligatoire pour la production ---
if [ "$DEPLOY_TARGET" = "prod" ]; then
  if [ "${DEPLOY_CONFIRM:-}" != "I_UNDERSTAND" ]; then
    echo "REFUS : déploiement production sans confirmation explicite." >&2
    echo "Relancer avec : DEPLOY_TARGET=prod DEPLOY_CONFIRM=I_UNDERSTAND ./scripts/deploy.sh $IMAGE_TAG $BASE_URL" >&2
    exit 2
  fi
  echo "Confirmation production reçue (DEPLOY_CONFIRM=I_UNDERSTAND)."
fi

# --- INC-20-031 : traçabilité artefact (le tag DOIT dériver du commit) ---
if ! docker image inspect "$IMAGE" >/dev/null 2>&1; then
  echo "Image $IMAGE introuvable localement — build requis :" >&2
  echo "  docker build -t $IMAGE --build-arg APP_VERSION=$IMAGE_TAG ." >&2
  exit 3
fi
echo "Image trouvée : $(docker image inspect -f '{{.Id}}' "$IMAGE" | cut -c1-19)"

# --- INC-20-033 : migrations Flyway contrôlées ---
# Flyway s'exécute au démarrage du conteneur (spring.flyway). Avant rollout prod,
# vérifier qu'aucune migration n'est en échec : consulter les logs de démarrage
# (org.flywaydb) ou GET /actuator/health/readiness une fois l'instance prête.
# Règle EXPAND_CONTRACT : toute migration doit être compatible N/N-1 (voir
# docs/DEPLOYMENT.md §Rollback) — jamais de down-migration automatique.

# --- INC-20-034 : smoke tests post-déploiement ---
./scripts/smoke-test.sh "$BASE_URL"

echo "== Déploiement $DEPLOY_TARGET vérifié — smoke tests OK =="
