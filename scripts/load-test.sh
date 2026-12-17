#!/usr/bin/env bash
# Test de charge minimaliste ASPEN Identity Service (ASP-ID-INC-20-038/039/042/043, WP-ID-078).
# Usage : ./scripts/load-test.sh <url> [concurrence] [duree_secondes]
#   défauts : concurrence=10, duree=30s. Requiert curl + bash.
# Sortie : codes HTTP, latences min/avg/p50/p95/p99/max, débit — baseline reproductible.
set -uo pipefail

URL="${1:?Usage: ./scripts/load-test.sh <url> [concurrency] [duration_s]}"
CONCURRENCY="${2:-10}"
DURATION="${3:-30}"
RESULTS="$(mktemp)"
trap 'rm -f "$RESULTS"' EXIT

worker() {
  local end=$((SECONDS + DURATION))
  while [ "$SECONDS" -lt "$end" ]; do
    local out
    out="$(curl -s -o /dev/null -w '%{http_code} %{time_total}' --max-time 10 "$URL" 2>/dev/null || echo "000 0")"
    echo "$out" >> "$RESULTS"
  done
}

echo "== Load test — $URL | concurrence=$CONCURRENCY duree=${DURATION}s =="
for i in $(seq 1 "$CONCURRENCY"); do worker & done
wait

total=$(wc -l < "$RESULTS")
[ "$total" -eq 0 ] && { echo "Aucune réponse — cible injoignable ?"; exit 1; }

# Latences en ms, triées
latencies=$(awk '{printf "%.0f\n", $2*1000}' "$RESULTS" | sort -n)
errors=$(awk '$1 != 200 && $1 != 401 && $1 != 403 {c++} END {print c+0}' "$RESULTS")
codes=$(awk '{print $1}' "$RESULTS" | sort | uniq -c | tr '\n' ' ')

pct() { # percentile from sorted stdin list
  local p="$1" n
  n=$(echo "$latencies" | wc -l)
  local idx=$(( (n * p + 99) / 100 ))
  [ "$idx" -lt 1 ] && idx=1
  echo "$latencies" | sed -n "${idx}p"
}
min=$(echo "$latencies" | head -1)
max=$(echo "$latencies" | tail -1)
avg=$(echo "$latencies" | awk '{s+=$1} END {printf "%.1f", s/NR}')
p50=$(pct 50); p95=$(pct 95); p99=$(pct 99)
rps=$(awk -v d="$DURATION" 'END {printf "%.1f", NR/d}' "$RESULTS")

echo "Requêtes : $total | Codes : $codes"
echo "Erreurs (hors 200/401/403) : $errors"
echo "Latence ms — min=$min avg=$avg p50=$p50 p95=$p95 p99=$p99 max=$max"
echo "Débit approx : $rps req/s"
