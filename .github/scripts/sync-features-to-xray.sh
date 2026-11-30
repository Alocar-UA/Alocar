#!/usr/bin/env bash
# Creates or updates the Xray Tests of the Gherkin scenarios from the .feature files: the
# repository is the source and Xray is kept in sync with it (QA Manual §2.3).
# Needs XRAY_CLIENT_ID and XRAY_CLIENT_SECRET; run from the root of the repository.
set -euo pipefail

base_url="${XRAY_BASE_URL:-https://xray.cloud.getxray.app}"
features_dir=backend/src/test/resources/features
work_dir="$(mktemp -d)"
trap 'rm -rf "$work_dir"' EXIT

# The credentials and the token go through stdin, so they never show in the process list.
token="$(jq -n '{client_id: env.XRAY_CLIENT_ID, client_secret: env.XRAY_CLIENT_SECRET}' \
  | curl -sS --fail-with-body --max-time 30 -H 'Content-Type: application/json' --data @- \
    "$base_url/api/v2/authenticate" | jq -r .)"
if [ -n "${GITHUB_ACTIONS:-}" ]; then
  echo "::add-mask::$token"
fi

(cd "$features_dir" && zip -q -r "$work_dir/features.zip" . -i '*.feature')

printf 'header = "Authorization: Bearer %s"\n' "$token" \
  | curl -sS --fail-with-body --max-time 120 --config - \
    -F "file=@$work_dir/features.zip;type=application/zip" \
    -o "$work_dir/response.json" \
    "$base_url/api/v2/import/feature?projectKey=SCRUM&source=alocar" \
  || { cat "$work_dir/response.json"; exit 1; }

jq -r '"Tests created or updated: \([.updatedOrCreatedTests[]?.key] | join(", "))",
  "Preconditions created or updated: \([.updatedOrCreatedPreconditions[]?.key] | join(", "))",
  "Errors: \(.errors // [] | tostring)"' "$work_dir/response.json"
jq -e '(.errors // []) == [] and ((.updatedOrCreatedTests // []) | length) > 0' \
  "$work_dir/response.json" > /dev/null
