#!/usr/bin/env bash
# Removes the deployment's containers and network; the data volumes and the secrets stay, so a new
# deployment/start.sh local app finds the data again. With --data, it removes them too.
#
# Usage: deployment/destroy.sh <target> [--data]
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
if [[ "${2:-}" == --data ]]; then
    compose down --volumes --remove-orphans
    rm -rf "$STATE"
    log "Removed the local deployment, its data, its secrets, and its recorded releases."
else
    compose down --remove-orphans
    log "Removed the local deployment; its data and secrets stay in the volumes and $STATE."
fi
