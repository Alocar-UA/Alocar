#!/usr/bin/env bash
# Decides what the staging workflow (.github/workflows/staging.yml) has to do for one commit of main:
#   ./scripts/staging-plan.sh <commit> [state-dir]
# Prints deploy=, e2e= and k6= (true/false) for $GITHUB_OUTPUT, and the reason of each on stderr.
#
# A step is needed when a file it depends on changed since the last commit on which that same step
# succeeded on staging (kept in <state-dir>/<step>-sha by the workflow). Comparing with the last
# success, not with the previous commit, means a failed or skipped run is never forgotten: the next
# merge runs the step again, whatever that merge changed. Needed too: no success yet, a commit that
# is not a descendant of the last success, FORCE=true (manual run) and, for deploy, a staging stack
# that is not running (STAGING_RUNNING=false).
set -euo pipefail

HEAD="${1:?usage: staging-plan.sh <commit> [state-dir]}"
STATE="${2:-${STAGING_STATE:-$HOME/alocar-staging/state}}"
FORCE="${FORCE:-false}"
STAGING_RUNNING="${STAGING_RUNNING:-true}"

# What each step depends on (extended regular expressions over the changed paths).
PIPELINE='^\.github/workflows/staging\.yml$|^scripts/staging-plan\.sh$|^docker-compose(\.deploy)?\.yml$'
APP="$PIPELINE|^(backend|frontend|simulator)/"
DEPLOY="$APP"
E2E="$APP|^e2e/"
# The load test calls the backend directly (not through the frontend) and uses the simulator (SLO3).
K6="$PIPELINE|^(backend|simulator|load-tests)/"
# Never needed for: documentation, and the unit and integration tests of the backend and the
# simulator (CI runs them; they are not part of the deployed images).
IGNORE='\.md$|^(backend|simulator)/src/test/'

needed() { # step regex
  local step="$1" regex="$2" file="$STATE/$1-sha" base changed
  if [ "$FORCE" = true ]; then
    echo "$step: manual run, everything runs" >&2
    return 0
  fi
  if [ "$step" = deploy ] && [ "$STAGING_RUNNING" != true ]; then
    echo "$step: the staging stack is not running" >&2
    return 0
  fi
  if [ ! -s "$file" ]; then
    echo "$step: never succeeded on staging yet" >&2
    return 0
  fi
  base="$(cat "$file")"
  if ! git merge-base --is-ancestor "$base" "$HEAD" 2>/dev/null; then
    echo "$step: last success ($base) is not an ancestor of $HEAD" >&2
    return 0
  fi
  changed="$(git diff -z --no-renames --name-only "$base" "$HEAD" | tr '\0' '\n' | grep -Ev "$IGNORE" | grep -E "$regex" || true)"
  if [ -n "$changed" ]; then
    echo "$step: changed since its last success ($base):" >&2
    while IFS= read -r path; do echo "  $path" >&2; done <<<"$changed"
    return 0
  fi
  echo "$step: nothing it depends on changed since its last success ($base), skipped" >&2
  return 1
}

for step in deploy e2e k6; do
  case "$step" in
    deploy) regex="$DEPLOY" ;;
    e2e) regex="$E2E" ;;
    k6) regex="$K6" ;;
  esac
  if needed "$step" "$regex"; then echo "$step=true"; else echo "$step=false"; fi
done
