# UNSUPPORTED, for research only: PostgreSQL 19 beta 3, the last beta with SQL/PGQ (CREATE PROPERTY GRAPH and
# GRAPH_TABLE, reverted on 2026-09-07 before beta 4), with Apache AGE's PostgreSQL 19 release candidate. Built on demand
# by scripts/research/build-postgresql-19-beta-probe.sh for the probe of
# research-sparql-and-cypher-as-query-languages-of-the-semantic-graph; never used by the product, CI, or a deployment.
FROM debian:trixie-slim AS build
ARG POSTGRESQL_TAG=REL_19_BETA3
ARG AGE_TAG=PG19/v1.8.0-rc0
RUN apt-get update && apt-get install -y --no-install-recommends build-essential bison flex perl pkg-config git \
        ca-certificates libicu-dev libreadline-dev zlib1g-dev && rm -rf /var/lib/apt/lists/*
RUN git clone --depth 1 --branch "$POSTGRESQL_TAG" https://github.com/postgres/postgres.git /src/postgres \
    && cd /src/postgres && ./configure --prefix=/usr/local/pgsql && make -j"$(nproc)" && make install
RUN git clone --depth 1 --branch "$AGE_TAG" https://github.com/apache/age.git /src/age \
    && cd /src/age && make PG_CONFIG=/usr/local/pgsql/bin/pg_config -j"$(nproc)" \
    && make PG_CONFIG=/usr/local/pgsql/bin/pg_config install

FROM debian:trixie-slim
RUN apt-get update && apt-get install -y --no-install-recommends libicu76 libreadline8t64 zlib1g locales \
    && rm -rf /var/lib/apt/lists/* && groupadd -r postgres && useradd -r -g postgres -d /var/lib/postgresql postgres \
    && mkdir -p /var/lib/postgresql/data && chown -R postgres:postgres /var/lib/postgresql
COPY --from=build /usr/local/pgsql /usr/local/pgsql
COPY entrypoint.sh /usr/local/bin/entrypoint.sh
ENV PATH=/usr/local/pgsql/bin:$PATH PGDATA=/var/lib/postgresql/data
LABEL org.opencontainers.image.description="UNSUPPORTED research probe: PostgreSQL 19 beta 3 with SQL/PGQ and Apache AGE PG19 rc0"
USER postgres
EXPOSE 5432
ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
