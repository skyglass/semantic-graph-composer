#!/usr/bin/env bash
# Records the migrations a deployment of Money Trail applied, with Flyway's checksums, beside its released models
# (META-INF/semantic-graph/releases/applied-<release>.json), so that a later build refuses to rewrite one of them
# (E-SGR-MIG-10) instead of Flyway refusing the deployment's next start. Commit the file with the release's files.
# psql in the reference database's container reads the history through the gateway, as schema-version.sh does.
#
# Usage: deployment/record-applied-migrations.sh <target> <gateway>
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"
gateway="${2:?Name the gateway instance, such as gw-1.}"
release="$(release_of money-trail-1)"
# shellcheck disable=SC2016 # expanded by the container's shell
applied="$(compose exec -T -e GATEWAY="$gateway" pg-reference sh -c 'PGPASSWORD="$(cat /run/secrets/money-trail.password)" \
    psql -X -A -t -F "|" -v ON_ERROR_STOP=1 \
    "host=$GATEWAY port=5432 dbname=semantic_graph user=money_trail sslmode=verify-full sslrootcert=/run/secrets/ca.pem channel_binding=disable" \
    -c "SELECT script, checksum FROM money_trail.semantic_graph_schema_history WHERE success AND checksum IS NOT NULL ORDER BY installed_rank"')"
record="$ROOT/semantic-graph-demo/src/main/resources/META-INF/semantic-graph/releases/applied-$release.json"
{
    echo '{'
    echo '  "migrations" : {'
    first=1
    while IFS='|' read -r script checksum; do
        [[ -n "$script" ]] || continue
        [[ "$script" =~ ^V[0-9]+__semantic_graph_[0-9]+_[0-9]+\.sql$ && "$checksum" =~ ^-?[0-9]+$ ]] || {
            echo "Unexpected row in the schema history: $script" >&2
            exit 1
        }
        if ((first)); then first=0; else echo ','; fi
        printf '    "%s" : %s' "$script" "$checksum"
    done <<< "$applied"
    echo
    echo '  }'
    echo '}'
} > "$record.tmp"
mv "$record.tmp" "$record"
log "Recorded the migrations release $release applied in $(basename "$record"); commit it with the release's files."
