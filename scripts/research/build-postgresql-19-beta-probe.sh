#!/usr/bin/env bash
# Builds the UNSUPPORTED research image of PostgreSQL 19 beta 3 with SQL/PGQ and Apache AGE's PostgreSQL 19 release
# candidate (semantic-graph-gateway-it/src/test/docker/postgresql-19-beta-probe/README.md). On demand only; never in CI.
set -euo pipefail
here="$(cd "$(dirname "$0")/../.." && pwd)"
docker build --load -t localhost/semantic-graph-probe-postgresql-19-beta3-age:1 \
    "$here/semantic-graph-gateway-it/src/test/docker/postgresql-19-beta-probe"
