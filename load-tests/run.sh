#!/usr/bin/env bash
# Runs the k6 load test in Docker: ./run.sh [smoke|short|full] [base-url]
# Needs DEMO_PASSWORD (password of the demo franchisee). DOCKER may name another command (e.g. "sudo -E docker": -E keeps DEMO_PASSWORD).
set -euo pipefail

PROFILE="${1:-${PROFILE:-smoke}}"
BASE_URL="${2:-${BASE_URL:-http://localhost:8080}}"
K6_IMAGE="${K6_IMAGE:-grafana/k6:2.4.0}"
DOCKER="${DOCKER:-docker}"
: "${DEMO_PASSWORD:?DEMO_PASSWORD em falta (password do franqueado de demonstração)}"

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RESULTS="$DIR/results"
mkdir -p "$RESULTS"
rm -f "$RESULTS/summary.md" "$RESULTS/summary.json"

status=0
$DOCKER run --rm --network host --user "$(id -u):$(id -g)" \
  -v "$DIR:/scripts:ro" -v "$RESULTS:/results" \
  -e PROFILE="$PROFILE" -e BASE_URL="$BASE_URL" -e DEMO_PASSWORD -e FRANCHISEE_EMAIL -e RESULTS_DIR=/results \
  "$K6_IMAGE" run --quiet /scripts/peak.js || status=$?

# If handleSummary cannot write, k6 still exits 0: treat a missing summary as a failure.
if [ "$status" -eq 0 ] && [ ! -s "$RESULTS/summary.md" ]; then
  echo "run.sh: k6 terminou sem escrever $RESULTS/summary.md" >&2
  status=1
fi
exit "$status"
