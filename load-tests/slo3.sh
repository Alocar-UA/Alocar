#!/usr/bin/env bash
# SLO3 (p95 of the telemetry delay < 5 s with 200 scooters), measured next to the k6 load test:
#   ./slo3.sh start [base-url]  registers SLO3_SCOOTERS (200) scooters through the API, starts a simulator with
#                               only them (the stack's own one stops meanwhile) and waits until their readings
#                               reach the backend
#   ./slo3.sh finish            stops that simulator, starts the stack's again and writes the SLO3 row of
#                               results/summary.md
# Run it from a clone with the Compose stack up (backend and mqtt). Needs DEMO_PASSWORD, curl, jq and node.
# DOCKER may name another command (e.g. "sudo -E docker").
set -euo pipefail

CMD="${1:?usage: slo3.sh start [base-url] | finish}"
BASE_URL="${2:-${BASE_URL:-http://localhost:8080}}"
API="${BASE_URL%/}/api/v1"
SCOOTERS="${SLO3_SCOOTERS:-200}"
HUB_CAPACITY=50 # the API's maximum
DOCKER="${DOCKER:-docker}"
FRANCHISEE_EMAIL="${FRANCHISEE_EMAIL:-franqueado.valedaria@alocar.demo}"
SIMULATOR=alocar-slo3-simulator

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(dirname "$DIR")"
RESULTS="$DIR/results"
mkdir -p "$RESULTS"

metrics() {
  (cd "$ROOT" && $DOCKER compose exec -T backend wget -qO- http://localhost:8081/actuator/prometheus)
}

readings() { # readings kept so far, from a file of backend metrics
  awk '/^alocar_telemetry_delay_seconds_count/ { s += $NF } END { printf "%d\n", s }' "$1"
}

call() { # method path [body]: prints the JSON answer, fails on a non-2xx status
  curl -sSf -X "$1" "$API$2" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' ${3:+-d "$3"}
}

start() {
  : "${DEMO_PASSWORD:?DEMO_PASSWORD em falta (password do franqueado de demonstração)}"
  local run login franchise subfleet hubs=() codes=() hub
  run="$(date +%s)"
  login="$(jq -n --arg e "$FRANCHISEE_EMAIL" --arg p "$DEMO_PASSWORD" '{email: $e, password: $p}' \
    | curl -sSf -H 'Content-Type: application/json' -d @- "$API/auth/login")"
  TOKEN="$(jq -r .token <<<"$login")"
  franchise="$(jq -r .franchiseId <<<"$login")"
  subfleet="$(call POST "/franchises/$franchise/subfleets" "{\"name\": \"Residência Carga SLO3 $run\"}" | jq -r .id)"
  for ((h = 1; h <= (SCOOTERS + HUB_CAPACITY - 1) / HUB_CAPACITY; h++)); do
    hubs+=("$(call POST "/subfleets/$subfleet/hubs" \
      "{\"name\": \"Hub Carga SLO3 $run $h\", \"block\": \"SLO3\", \"capacity\": $HUB_CAPACITY}" | jq -r .id)")
  done
  for ((i = 0; i < SCOOTERS; i++)); do
    hub="${hubs[$((i / HUB_CAPACITY))]}"
    codes+=("$((i / HUB_CAPACITY + 1)) $(call POST "/hubs/$hub/scooters" | jq -r .code)")
  done

  # The simulator's scenario: the same scooter codes, at rest in their hubs, one reading every 5 s (BR9).
  {
    printf 'fleetId: alocar\nsimulation:\n  emissionIntervalSeconds: 5\n  seed: 42\n'
    printf '  faultProbability: 0\n  tripProbability: 0\nhubs:\n'
    for ((h = 1; h <= ${#hubs[@]}; h++)); do
      printf '  - { id: slo3-hub-%d, name: Hub Carga SLO3 %d, position: { lat: 40.63%02d, lon: -8.6590 } }\n' "$h" "$h" "$h"
    done
    printf 'vehicles:\n'
    for entry in "${codes[@]}"; do
      printf '  - { id: %s, type: E_SCOOTER, hub: slo3-hub-%s, battery: 80 }\n' "${entry#* }" "${entry%% *}"
    done
  } >"$RESULTS/slo3-scenario.yml"

  (cd "$ROOT" && $DOCKER compose build -q simulator)
  $DOCKER rm -f "$SIMULATOR" >/dev/null 2>&1 || true
  # The stack's simulator reports every scooter of the app, so these 200 too: twice the readings, and rides
  # for the ones k6 picks up. Only this one, with exactly 200 scooters, during the measurement.
  (cd "$ROOT" && $DOCKER compose stop simulator >/dev/null)
  (cd "$ROOT" && $DOCKER compose run -d --no-deps --name "$SIMULATOR" \
    -v "$RESULTS/slo3-scenario.yml:/slo3/scenario.yml:ro" \
    -e SIMULATOR_SCENARIO_FILE=file:/slo3/scenario.yml -e SIMULATOR_MQTT_CLIENT_ID=alocar-slo3 \
    -e SIMULATOR_FLEET_FOLLOW=false simulator >/dev/null)

  # Count from the first readings on, so the simulator's start-up is not taken as lost telemetry.
  local before
  metrics >"$RESULTS/slo3-metrics-start.txt"
  before="$(readings "$RESULTS/slo3-metrics-start.txt")"
  for ((t = 0; t < 120; t++)); do
    metrics >"$RESULTS/slo3-metrics-start.txt"
    if [ "$(readings "$RESULTS/slo3-metrics-start.txt")" -gt "$before" ]; then
      date +%s >"$RESULTS/slo3-start"
      echo "slo3.sh: $SCOOTERS trotinetes a publicar telemetria"
      return 0
    fi
    sleep 1
  done
  echo "slo3.sh: nenhuma leitura do simulador chegou ao backend em 2 min" >&2
  $DOCKER logs "$SIMULATOR" | tail -20 >&2
  return 1
}

finish() {
  local seconds
  seconds="$(($(date +%s) - $(cat "$RESULTS/slo3-start")))"
  metrics >"$RESULTS/slo3-metrics-end.txt"
  $DOCKER rm -f "$SIMULATOR" >/dev/null
  (cd "$ROOT" && $DOCKER compose start simulator >/dev/null)
  node "$DIR/slo3-report.js" "$RESULTS/slo3-metrics-start.txt" "$RESULTS/slo3-metrics-end.txt" \
    "$SCOOTERS" "$seconds" "$RESULTS/summary.md"
}

case "$CMD" in
  start) start ;;
  finish) finish ;;
  *) echo "usage: slo3.sh start [base-url] | finish" >&2; exit 2 ;;
esac
