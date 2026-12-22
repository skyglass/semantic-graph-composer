#!/usr/bin/env bash
# Proves the secret gates of ADR-47 in a throwaway repository: the pre-commit hook refuses a commit with a canary
# secret, scripts/check-for-secrets.sh fails on the same secret committed with --no-verify, and both fail when gitleaks
# is missing. The canary is put together at run time, so this file holds no secret and push protection has nothing to
# stop. It reads no real secret.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
failures=0
# Runs a command that must fail with the reason named, a text of its output.
expect_failure() {
    local what="$1" reason="$2"; shift 2
    if "$@" > "$work/output" 2>&1; then
        echo "FAILED: $what passed." >&2
        failures=$((failures + 1))
    elif ! grep -q -F "$reason" "$work/output"; then
        echo "FAILED: $what was refused, but not because '$reason':" >&2
        cat "$work/output" >&2
        failures=$((failures + 1))
    elif grep -q -F "$canary" "$work/output"; then
        echo "FAILED: $what printed the secret." >&2
        failures=$((failures + 1))
    else
        echo "ok: $what was refused ($reason)."
    fi
}
repository="$work/repository"
git init -q "$repository"
git -C "$repository" config user.name canary
git -C "$repository" config user.email canary@example.invalid
cp "$root/.gitleaks.toml" "$repository/"
mkdir -p "$repository/.githooks"
cp "$root/.githooks/pre-commit" "$repository/.githooks/"
git -C "$repository" config core.hooksPath .githooks
git -C "$repository" add .gitleaks.toml .githooks
git -C "$repository" commit -q --no-verify -m "Start"
# A GitHub token's shape with random characters: no real token.
canary="ghp_$(openssl rand -hex 18)"
printf 'token = "%s"\n' "$canary" > "$repository/settings.properties"
git -C "$repository" add settings.properties
expect_failure "a commit with a canary secret" "The commit holds a secret" git -C "$repository" commit -q -m "Add a canary"
git -C "$repository" commit -q --no-verify -m "Add a canary past the hook"
expect_failure "a history with a canary secret" "gitleaks found a secret" "$root/scripts/check-for-secrets.sh" "$repository"
# Without gitleaks on the PATH: neither gate may pass silently.
bare="$work/bin"
mkdir -p "$bare"
for tool in bash git cat dirname mkdir; do ln -s "$(command -v "$tool")" "$bare/$tool"; done
expect_failure "the history check without gitleaks" "gitleaks is not installed" env PATH="$bare" "$root/scripts/check-for-secrets.sh" "$root"
printf 'clean\n' > "$repository/clean.txt"
git -C "$repository" add clean.txt
expect_failure "a commit without gitleaks" "gitleaks is not installed" env PATH="$bare" git -C "$repository" commit -q -m "Add a clean file"
if ((failures > 0)); then exit 1; fi
echo "The secret gates refused every canary."
