#!/usr/bin/env bash
# Builds SQL Gateway Composer, the reference project, at the commit named in sql-gateway-composer.commit, and installs
# the gateway, its JDBC driver, and its test support into the local Maven repository (ADR-32). The integration tests of
# semantic-graph-gateway-it then run against it: ./mvnw verify -Psql-gateway-composer. It needs git, JDK 25, and the
# network; it reads no secret. SQL_GATEWAY_COMPOSER_REPOSITORY may name another clone, such as a local one.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
commit="$(tr -d '[:space:]' < "$root/sql-gateway-composer.commit")"
if [[ ! "$commit" =~ ^[0-9a-f]{40}$ ]]; then
    echo "sql-gateway-composer.commit must hold one full commit hash, not '$commit'." >&2
    exit 1
fi
repository="${SQL_GATEWAY_COMPOSER_REPOSITORY:-https://github.com/skyglass/sql-gateway-composer.git}"
expected="$(sed -n 's:.*<sql-gateway-composer.version>\(.*\)</sql-gateway-composer.version>.*:\1:p' "$root/parent/pom.xml")"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
git -C "$work" init -q
git -C "$work" fetch -q --depth 1 "$repository" "$commit"
git -C "$work" -c advice.detachedHead=false checkout -q FETCH_HEAD
built="$(sed -n 's:.*<revision>\(.*\)</revision>.*:\1:p' "$work/pom.xml" "$work/parent/pom.xml" | head -1)"
if [[ "$built" != "$expected" ]]; then
    echo "The pinned commit builds version $built, but parent/pom.xml expects sql-gateway-composer.version $expected." >&2
    exit 1
fi
# This project's Maven wrapper builds it, so both builds use one Maven, already downloaded by this project.
"$root/mvnw" -f "$work/pom.xml" -B -ntp -q install -DskipTests -DskipITs -DskipUnitTests=true \
    -Dmaven.test.skip.exec=true -pl .,parent,sgc-gateway,sgc-jdbc,sgc-test-support -am
# Each module's POM names its generated parent, which is no module of the build: install them, with their version.
for generated in "$work"/sgc-*/sgc_generated_parent.pom; do
    sed "s:\${revision}:$built:g" "$generated" > "$generated.installed"
    "$root/mvnw" -B -ntp -q install:install-file -Dfile="$generated.installed" -DpomFile="$generated.installed" \
        -Dpackaging=pom
done
echo "Installed SQL Gateway Composer $built at $commit."
