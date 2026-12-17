#!/usr/bin/env bash
# Smoke tests post-déploiement ASPEN Identity Service (ASP-ID-INC-20-034, WP-ID-077).
# Usage : ./scripts/smoke-test.sh [BASE_URL]   (défaut http://localhost:8080)
# Exige curl. Codes de sortie : 0 = tous les contrôles OK, 1 = au moins un échec.
set -euo pipefail

BASE_URL="${1:-${SMOKE_BASE_URL:-http://localhost:8080}}"
BASE_URL="${BASE_URL%/}"
FAILURES=0

check() { # check <nom> <attendu_http> <url> [grep_pattern]
  local name="$1" expected="$2" url="$3" pattern="${4:-}"
  local code body
  code="$(curl -s -o /tmp/aspen-smoke-body -w '%{http_code}' --max-time 10 "$url" || echo 000)"
  body="$(cat /tmp/aspen-smoke-body 2>/dev/null || true)"
  if [ "$code" != "$expected" ]; then
    echo "FAIL  $name — HTTP $code (attendu $expected) sur $url"
    FAILURES=$((FAILURES + 1)); return
  fi
  if [ -n "$pattern" ] && ! grep -q "$pattern" <<<"$body"; then
    echo "FAIL  $name — corps inattendu sur $url : $body"
    FAILURES=$((FAILURES + 1)); return
  fi
  echo "OK    $name — HTTP $code"
}

echo "== Smoke tests Identity Service — $BASE_URL =="

check "liveness"        200 "$BASE_URL/actuator/health/liveness" '"status":"UP"\|UP'
check "readiness"       200 "$BASE_URL/actuator/health/readiness" 'UP'
# Endpoints sensibles : 401 sans credential = exposition maîtrisée (INC-19, security config)
check "info-secured"    401 "$BASE_URL/actuator/info"
check "auth-required"   401 "$BASE_URL/api/v1/identities/me"
check "prometheus-secured" 401 "$BASE_URL/actuator/prometheus"
# /api-docs non vérifié : exposition dépendante du profil (swagger-public off en prod).

echo "== Résultat : $FAILURES échec(s) =="
[ "$FAILURES" -eq 0 ]
