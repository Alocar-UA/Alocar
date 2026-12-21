#!/usr/bin/env bash
# US04 demo (SCRUM-92): the simulator never moves a scooter that a resident picked up, so this publishes
# the readings of one ride: the scooter leaves Hub Bloco A and, when you press Enter, is locked back there,
# which ends the use. Pick up the scooter in the app first; the stack must be running.
#
# Usage: scripts/demo-lock.sh [scooter code] [docker compose options]
#   scripts/demo-lock.sh TR-001
# The simulator also reports TR-001 to TR-005 locked at their hubs, so it is stopped during the ride and
# started again at the end.
set -euo pipefail

code="${1:-TR-001}"
shift || true
hub_lat=40.6310
hub_lon=-8.6590

publish() { # lock state, latitude, hub id (JSON), speed
  local now id
  now="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  id="$(cat /proc/sys/kernel/random/uuid)"
  docker compose "${compose[@]}" exec -T mqtt mosquitto_pub -q 1 \
    -t "fleet/alocar/vehicles/$code/telemetry" \
    -m "{\"schemaVersion\":\"1.0.0\",\"messageId\":\"$id\",\"type\":\"telemetry\",\"timestamp\":\"$now\",\"fleetId\":\"alocar\",\"vehicleId\":\"$code\",\"data\":{\"batteryPercent\":80,\"lockState\":\"$1\",\"position\":{\"lat\":$2,\"lon\":$hub_lon},\"hubId\":$3,\"faultCode\":null,\"speedKmh\":$4}}"
}

compose=("$@")
docker compose "${compose[@]}" stop simulator
trap 'docker compose "${compose[@]}" start simulator' EXIT

echo "$code left Hub Bloco A. Press Enter to lock it back at the hub."
until read -r -t 5; do
  publish unlocked 40.6337 null 15
done
sleep 1
publish locked "$hub_lat" '"hub-bloco-a"' 0
echo "$code is locked at Hub Bloco A: the use has ended."
