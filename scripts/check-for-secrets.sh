#!/usr/bin/env bash
# The repository's secret gate of the local CI and the CI build (ADR-47): gitleaks over the whole git history of the
# repository named (default: this checkout) with .gitleaks.toml. It fails when it finds a secret, and also when gitleaks
# is missing, so that a missing tool never passes as a clean history. Findings are redacted.
#
# Usage: scripts/check-for-secrets.sh [repository]
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
repository="${1:-$root}"
if ! command -v gitleaks > /dev/null; then
    echo "gitleaks is not installed, so the history was not checked: run scripts/install-gitleaks.sh." >&2
    exit 1
fi
if ! gitleaks git "$repository" --config "$root/.gitleaks.toml" --no-banner --redact --log-level error; then
    echo "gitleaks found a secret in the git history of $repository: see the redacted findings above; remove it from" \
        "the history and rotate it." >&2
    exit 1
fi
echo "gitleaks found no secret in the git history of $repository."
