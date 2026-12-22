#!/usr/bin/env bash
# The DBA's setup of the reference database at its first start, by the reference project's user guide ("Set up the
# database") and the library's test kit: the gateway's apply and catalog logins, and Money Trail's login with its own
# schema, which the gateway's apply login writes. Runs as postgres on the local socket; the passwords come from files.
set -euo pipefail
password() { cat "/run/secrets/$1.password"; }
psql -v ON_ERROR_STOP=1 --username postgres --dbname semantic_graph \
    -v apply_password="$(password sgc-apply)" -v catalog_password="$(password sgc-catalog)" \
    -v money_trail_password="$(password money-trail)" <<'SQL'
CREATE EXTENSION IF NOT EXISTS age;
CREATE ROLE sgc_apply LOGIN PASSWORD :'apply_password';
GRANT CONNECT ON DATABASE semantic_graph TO sgc_apply;
CREATE SCHEMA sgc_apply AUTHORIZATION sgc_apply;
CREATE ROLE sgc_catalog LOGIN PASSWORD :'catalog_password';
GRANT CONNECT ON DATABASE semantic_graph TO sgc_catalog;
CREATE ROLE money_trail LOGIN PASSWORD :'money_trail_password';
CREATE SCHEMA money_trail AUTHORIZATION money_trail;
-- Apache AGE creates a graph's tables with operator classes of ag_catalog, found on the search path.
ALTER ROLE money_trail SET search_path = money_trail, ag_catalog, public;
GRANT CREATE ON DATABASE semantic_graph TO money_trail;
GRANT USAGE ON SCHEMA ag_catalog TO money_trail;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA ag_catalog TO money_trail;
GRANT USAGE ON SCHEMA money_trail TO sgc_apply;
ALTER DEFAULT PRIVILEGES FOR ROLE money_trail IN SCHEMA money_trail
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO sgc_apply;
-- The repository reads the dead letters of its asynchronous saves (E-SGR-SPR-7).
GRANT USAGE ON SCHEMA sgc_apply TO money_trail;
ALTER DEFAULT PRIVILEGES FOR ROLE sgc_apply IN SCHEMA sgc_apply GRANT SELECT ON TABLES TO money_trail;
SQL
