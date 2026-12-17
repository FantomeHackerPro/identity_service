#!/usr/bin/env bash
# Sauvegarde PostgreSQL automatisée ASPEN Identity Service (ASP-ID-INC-20-050/052, WP-ID-079).
# Usage : ./scripts/backup.sh
# Variables :
#   DB_HOST DB_PORT DB_NAME DB_USER DB_PASSWORD (ou PGPASSWORD / .pgpass)
#   BACKUP_DIR        répertoire de destination (défaut ./backups)
#   BACKUP_RETENTION  nombre de dumps à conserver (défaut 14)
#   BACKUP_GPG_RECIPIENT  optionnel : identifiant clé publique GPG pour chiffrement (INC-20-052)
#   BACKUP_LABEL      étiquette libre (défaut hostname-timestamp)
# Sortie : <BACKUP_DIR>/<label>.dump[.gpg] + <label>.manifest
# Le chiffrement GPG est appliqué AVANT écriture si BACKUP_GPG_RECIPIENT est défini ;
# le dump en clair n'est jamais persisté dans ce cas.
set -euo pipefail

: "${DB_HOST:?DB_HOST requis}"
: "${DB_NAME:?DB_NAME requis}"
DB_PORT="${DB_PORT:-5432}"
DB_USER="${DB_USER:-postgres}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
BACKUP_RETENTION="${BACKUP_RETENTION:-14}"
BACKUP_LABEL="${BACKUP_LABEL:-$(hostname)-$(date -u +%Y%m%dT%H%M%SZ)}"

export PGPASSWORD="${DB_PASSWORD:-${PGPASSWORD:-}}"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR" 2>/dev/null || true

DUMP_FILE="$BACKUP_DIR/${BACKUP_LABEL}.dump"
FINAL_FILE="$DUMP_FILE"
MANIFEST_FILE="$BACKUP_DIR/${BACKUP_LABEL}.manifest"

SUCCESS=0
cleanup() { [ "$SUCCESS" = "1" ] || rm -f "$DUMP_FILE" "${DUMP_FILE}.gpg"; }
trap cleanup EXIT

echo "== Backup Identity Service — $DB_NAME @ $DB_HOST:$DB_PORT =="

# Dump custom compressé (pg_dump -Fc) : restauration sélective possible via pg_restore.
pg_dump \
  --host="$DB_HOST" --port="$DB_PORT" --username="$DB_USER" \
  --dbname="$DB_NAME" \
  --format=custom --compress=6 \
  --no-owner --no-privileges \
  --file="$DUMP_FILE"

DUMP_SIZE="$(du -h "$DUMP_FILE" | cut -f1)"
DUMP_SHA="$(sha256sum "$DUMP_FILE" | cut -d' ' -f1)"

# Chiffrement au repos (INC-20-052) : GPG symétrique asymétrique avec clé publique seule.
if [ -n "${BACKUP_GPG_RECIPIENT:-}" ]; then
  gpg --batch --yes --trust-model always \
      --recipient "$BACKUP_GPG_RECIPIENT" \
      --output "${DUMP_FILE}.gpg" \
      --encrypt "$DUMP_FILE"
  rm -f "$DUMP_FILE"
  FINAL_FILE="${DUMP_FILE}.gpg"
  ENC="gpg:${BACKUP_GPG_RECIPIENT}"
else
  ENC="none"
  echo "WARN  BACKUP_GPG_RECIPIENT absent — dump NON chiffré (à proscrire hors jetable)" >&2
fi

# Manifeste : traçabilité dump <-> restauration (INC-20-053/054).
{
  echo "label=$BACKUP_LABEL"
  echo "created_at=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "db=$DB_NAME host=$DB_HOST port=$DB_PORT user=$DB_USER"
  echo "file=$(basename "$FINAL_FILE")"
  echo "size=$DUMP_SIZE"
  echo "sha256=$DUMP_SHA"
  echo "encryption=$ENC"
  echo "tool=pg_dump format=custom compress=6"
} > "$MANIFEST_FILE"

# Le dump + manifeste sont complets : ne plus les supprimer en cas d'échec ultérieur.
SUCCESS=1

# Rétention glissante : conserve les BACKUP_RETENTION plus récents dumps+manifestes.
OLD_FILES="$(ls -1t "$BACKUP_DIR"/*.dump "$BACKUP_DIR"/*.dump.gpg 2>/dev/null | tail -n +$((BACKUP_RETENTION + 1)) || true)"
if [ -n "$OLD_FILES" ]; then
  while IFS= read -r old; do
    [ -n "$old" ] || continue
    base="${old%.gpg}"; base="${base%.dump}"
    rm -f "$old" "$base.dump" "$base.dump.gpg" "$base.manifest"
  done <<< "$OLD_FILES"
fi

echo "OK    backup écrit : $FINAL_FILE ($DUMP_SIZE) sha256=$DUMP_SHA enc=$ENC"
echo "      manifeste   : $MANIFEST_FILE"
