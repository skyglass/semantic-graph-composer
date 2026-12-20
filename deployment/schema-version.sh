#!/usr/bin/env bash
# Prints the last schema version of Money Trail that a gateway instance shows to Money Trail's login: psql in the
# reference database's container connects to the gateway's PostgreSQL protocol with TLS, verifying the gateway's
# certificate; the password goes from the mounted file into psql's environment only.
#
# Usage: deployment/schema-version.sh <target> <gateway>
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
gateway="${2:?Name the gateway instance, such as gw-1.}"
# shellcheck disable=SC2016 # expanded by the container's shell
compose exec -T -e GATEWAY="$gateway" pg-reference sh -c 'PGPASSWORD="$(cat /run/secrets/money-trail.password)" \
    psql -X -A -t -v ON_ERROR_STOP=1 \
    "host=$GATEWAY port=5432 dbname=semantic_graph user=money_trail sslmode=verify-full sslrootcert=/run/secrets/ca.pem channel_binding=disable" \
    -c "SELECT max(version::int) FROM money_trail.semantic_graph_schema_history WHERE success"' | tr -d '[:space:]'
