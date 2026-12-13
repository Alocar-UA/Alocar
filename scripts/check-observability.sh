#!/usr/bin/env bash
# Checks that Prometheus scrapes the backend and that Grafana has the provisioned dashboard.
# Usage: scripts/check-observability.sh   (stack already running: docker compose up -d --wait)
# Env: PROMETHEUS_URL (default http://localhost:9090), GRAFANA_URL (default http://localhost:3000)
set -euo pipefail

PROMETHEUS_URL="${PROMETHEUS_URL:-http://localhost:9090}"
GRAFANA_URL="${GRAFANA_URL:-http://localhost:3000}"
TIMEOUT="${CHECK_TIMEOUT:-90}"

# retry <description> <command...>: runs the command until it succeeds or TIMEOUT seconds pass.
retry() {
  local what="$1"; shift
  local deadline=$((SECONDS + TIMEOUT))
  until "$@" >/dev/null 2>&1; do
    if (( SECONDS >= deadline )); then
      echo "FAIL: $what (gave up after ${TIMEOUT}s)" >&2
      exit 1
    fi
    sleep 3
  done
  echo "OK:   $what"
}

prometheus_ready() { curl -fs "$PROMETHEUS_URL/-/ready"; }

backend_up() {
  local value
  value=$(curl -fsG "$PROMETHEUS_URL/api/v1/query" --data-urlencode 'query=up{job="alocar-backend"}' \
    | jq -r '.data.result[0].value[1]')
  [ "$value" = "1" ]
}

health_probe_ok() {
  local value
  value=$(curl -fsG "$PROMETHEUS_URL/api/v1/query" --data-urlencode 'query=probe_success{job="alocar-health"}' \
    | jq -r '.data.result[0].value[1]')
  [ "$value" = "1" ]
}

slo_alerts_loaded() {
  curl -fs "$PROMETHEUS_URL/api/v1/rules" \
    | jq -e '[.data.groups[].rules[].name] | (index("AlocarSLO6Availability") != null and index("AlocarSLO4AlertDetection") != null and index("AlocarSLO3TelemetryDelay") != null)'
}

grafana_db_ok() {
  [ "$(curl -fs "$GRAFANA_URL/api/health" | jq -r '.database')" = "ok" ]
}

dashboard_found() {
  curl -fsG "$GRAFANA_URL/api/search" --data-urlencode 'query=Alocar' \
    | jq -e 'any(.[]; .uid == "alocar-overview")'
}

retry "Prometheus is ready ($PROMETHEUS_URL)" prometheus_ready
retry "Prometheus scrapes the backend (up{job=\"alocar-backend\"} == 1)" backend_up
retry "The health probe succeeds (probe_success{job=\"alocar-health\"} == 1, SLO6)" health_probe_ok
retry "Prometheus loaded the SLO alert rules" slo_alerts_loaded
retry "Grafana is healthy, database ok ($GRAFANA_URL)" grafana_db_ok
retry "Grafana has the dashboard alocar-overview (anonymous viewer)" dashboard_found
echo "Observability checks passed."
