#!/usr/bin/env bash
# Installs gitleaks at the pinned version, verified against the pinned checksum of its release archive (ADR-47), into
# GITLEAKS_DIR (default ~/.local/bin). It does nothing when that version is installed there already. Needs curl, tar,
# and sha256sum; reads no secret.
set -euo pipefail
readonly VERSION=8.30.1
case "$(uname -m)" in
    x86_64) arch=x64; sha256=551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb ;;
    aarch64 | arm64) arch=arm64; sha256=e4a487ee7ccd7d3a7f7ec08657610aa3606637dab924210b3aee62570fb4b080 ;;
    *) echo "No pinned gitleaks for $(uname -m); install gitleaks $VERSION by hand." >&2; exit 1 ;;
esac
dir="${GITLEAKS_DIR:-$HOME/.local/bin}"
if [[ -x "$dir/gitleaks" ]] && [[ "$("$dir/gitleaks" version)" == "$VERSION" ]]; then
    echo "gitleaks $VERSION is installed in $dir."
    exit 0
fi
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
archive="gitleaks_${VERSION}_linux_$arch.tar.gz"
curl -sSfL -o "$work/$archive" "https://github.com/gitleaks/gitleaks/releases/download/v$VERSION/$archive"
echo "$sha256  $work/$archive" | sha256sum --check --quiet
tar -xzf "$work/$archive" -C "$work" gitleaks
mkdir -p "$dir"
install -m 0755 "$work/gitleaks" "$dir/gitleaks"
echo "Installed gitleaks $VERSION in $dir (checksum verified)."
