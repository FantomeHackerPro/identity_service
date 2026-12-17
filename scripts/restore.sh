#!/usr/bin/env bash
# Restauration PostgreSQL ASPEN Identity Service (ASP-ID-INC-20-051/053, WP-ID-079).
# Usage : ./scripts/restore.sh <dump_file> [--confirm]
#   dump_file : fichier .dump ou .dump.gpg produit par scripts/backup.sh
# Sécurité : exige --confirm ou RESTORE_CONFIRM=I_UNDERSTAND ; refuse la cible 'prod'
# sans DEPLOY_CONFIRM=I_UNDERSTAND. En cas de .gpg, exige BACKUP_GPG_KEYRING (clé privée).
set -euo pipefail

DUMP_FILE="${1:-}"
CONFIRM="${2:-}"
: "${DB_HOST:?DB_HOST requis}"
: "${DB_NAME:?DB_NAME requis}"
DB_PORT="${DB_PORT:-5432}"
DB_USER="${DB_USER:-postgres}"
export PGPASSWORD="${DB_PASSWORD:-${PGPASSWORD:-}}"

[ -n "$DUMP_FILE" ] && [ -f "$DUMP_FILE" ] || { echo "ERREUR : dump introuvable : '$DUMP_FILE'" >&2; exit 2; }

WORK_FILE="$DUMP_FILE"
if [[ "$DUMP_FILE" == *.gpg ]]; then
  : "${BACKUP_GPG_KEYRING:?BACKUP_GPG_KEYRING requis pour un dump chiffré}"
  WORK_FILE="${DUMP_FILE%.gpg}.dec.dump"
  gpg --batch --yes --homedir "$BACKUP_GPG_KEYRING" --decrypt --output "$WORK_FILE" "$DUMP_FILE"
  trap 'rm -f "$WORK_FILE"' EXIT
fi

if [ "$CONFIRM" != "--confirm" ] && [ "${RESTORE_CONFIRM:-}" != "I_UNDERSTAND" ]; then
  echo "REFUS : restauration destructive. Relancer avec --confirm ou RESTORE_CONFIRM=I_UNDERSTAND." >&2
  exit 3
fi
if [ "${ASPN_ENV:-${SPRING_PROFILES_ACTIVE:-}}" = "prod" ] && [ "${DEPLOY_CONFIRM:-}" != "I_UNDERSTAND" ]; then
  echo "REFUS : restauration en profil prod exige DEPLOY_CONFIRM=I_UNDERSTAND." >&2
  exit 3
fi

echo "== Restauration Identity Service — $DB_NAME @ $DB_HOST:$DB_PORT depuis $(basename "$DUMP_FILE") =="
echo "ATTENTION : pg_restore --clean supprimera les objets existants de $DB_NAME."

pg_restore \
  --host="$DB_HOST" --port="$DB_PORT" --username="$DB_USER" \
  --dbname="$DB_NAME" \
  --clean --if-exists --no-owner --no-privileges \
  --exit-on-error \
  "$WORK_FILE"

echo "OK    restauration terminée. Vérifier :"
echo "      - flyway_schema_history cohérent (mvnw flyway:info ou SELECT version,description,success FROM flyway_schema_history ORDER BY installed_rank)"
echo "      - /actuator/health/readiness UP"
echo "      - smoke-test.sh"
