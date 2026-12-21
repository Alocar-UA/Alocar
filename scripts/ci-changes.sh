#!/usr/bin/env bash
# SCRUM-1152: decides which CI jobs (.github/workflows/ci.yml) a pull request needs:
#   ./scripts/ci-changes.sh [changed-files-file]
# Prints one <job>=true|false line per job for $GITHUB_OUTPUT, and the reason on stderr.
#
# A job is needed when the pull request changes a file it depends on. Everything runs when:
#   - the event is not a pull request (push to main, manual run): cd.yml needs backend, frontend
#     and smoke-test to have passed, not been skipped, on the commit of main it deploys;
#   - the pull request changes the CI itself (this script or ci.yml), or a file every subproject
#     reads (.editorconfig, which Prettier follows, and .gitattributes);
#   - the changed files cannot be worked out.
# With no argument, the changed files are those of the merge commit GitHub builds for the pull
# request (HEAD) against its first parent, the tip of the base branch: exactly what the pull
# request would change. Moving a pull request to another base (event "edited") runs CI again, so
# the jobs are always worked out against the base it will be merged into. The argument (one path per line) is for trying the rules locally.
set -euo pipefail

JOBS=(backend frontend simulator contract dependency_scan smoke_test e2e_code load_test_code)

# Extended regular expression of the paths each job depends on.
declare -A PATHS=(
  [backend]='^backend/'
  [frontend]='^frontend/'
  [simulator]='^simulator/'
  [contract]='^simulator/contract/'
  [dependency_scan]='^(backend|frontend|simulator|e2e)/'
  [smoke_test]='^(backend|frontend|simulator|observability)/|^docker-compose\.yml$|^scripts/check-observability\.sh$'
  [e2e_code]='^e2e/'
  [load_test_code]='^load-tests/'
)
CI_ITSELF='^\.github/workflows/ci\.yml$|^scripts/ci-changes\.sh$'
REPO_WIDE='^\.editorconfig$|^\.gitattributes$'

all() {
  echo "Running every job: $1" >&2
  for job in "${JOBS[@]}"; do
    echo "$job=true"
  done
  exit 0
}

if [ $# -ge 1 ]; then
  changed=$(cat "$1")
else
  [ "${GITHUB_EVENT_NAME:-}" = pull_request ] || all "event ${GITHUB_EVENT_NAME:-unknown}, not a pull request"
  # --no-renames: a moved file counts at its old path too. -z: paths verbatim, never quoted (git
  # quotes a path with accents, e.g. "backend/a\303\247.java", and ^backend/ would miss it).
  changed=$(git diff -z --no-renames --name-only HEAD^1 HEAD 2>/dev/null | tr '\0' '\n') ||
    all "the changed files cannot be worked out"
fi

[ -n "$changed" ] || all "no changed file found"
if grep -Eq "$CI_ITSELF" <<<"$changed"; then
  all "the pull request changes the CI itself"
fi
if grep -Eq "$REPO_WIDE" <<<"$changed"; then
  all "the pull request changes a file every subproject reads"
fi

for job in "${JOBS[@]}"; do
  if grep -Eq "${PATHS[$job]}" <<<"$changed"; then
    echo "$job=true"
    echo "$job: needed" >&2
  else
    echo "$job=false"
    echo "$job: skipped, no file it depends on changed" >&2
  fi
done
