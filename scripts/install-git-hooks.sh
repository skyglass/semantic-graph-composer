#!/usr/bin/env bash
# Installs the repository's git hooks for this checkout (ADR-47): gitleaks at its pinned version, and the hooks of
# .githooks through core.hooksPath. Run it once per clone.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
"$root/scripts/install-gitleaks.sh"
git -C "$root" config core.hooksPath .githooks
echo "The pre-commit hook checks every commit of $root for secrets."
