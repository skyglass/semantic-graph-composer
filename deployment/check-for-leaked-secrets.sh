#!/usr/bin/env bash
# The canary-secret check: searches for the values of the deployment's generated secrets in the git history of this
# checkout, in the containers' logs, and in the files named (a script's or a test's output), and runs gitleaks over the
# history (scripts/check-for-secrets.sh), failing when gitleaks is missing. It prints where a value was found, never the value.
#
# Usage: deployment/check-for-leaked-secrets.sh <target> [file]...
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
shift
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
umask 077
# One value per line: every password and access key (the certificates are not secret; their keys are not on one line).
cat "$SECRETS"/*/*.password "$SECRETS/seaweedfs/access-key-id" "$SECRETS/seaweedfs/secret-access-key" | sort -u \
    > "$work/values"
found=0
search() {
    local where="$1" file="$2"
    if grep -q -F -f "$work/values" "$file"; then
        echo "A secret value is in $where." >&2
        found=1
    fi
}
git -C "$ROOT" log -p --all > "$work/history"
search "the git history" "$work/history"
compose logs --no-color > "$work/logs" 2>&1 || true
search "the containers' logs" "$work/logs"
for file in "$@"; do
    search "$file" "$file"
done
# gitleaks over the history, which fails when gitleaks is missing (scripts/install-gitleaks.sh installs it).
if ! "$ROOT/scripts/check-for-secrets.sh" > "$work/gitleaks" 2>&1; then
    cat "$work/gitleaks" >&2
    found=1
fi
if ((found)); then exit 1; fi
log "No secret of the local deployment is in the git history, the containers' logs, or $# more files; gitleaks found none."
