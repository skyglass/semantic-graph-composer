#!/usr/bin/env bash
# Generates the secrets of the local deployment once, as files readable by their owner only, outside the repository:
# every password, the deployment's certificate authority, and the certificates of the reference database, the
# gateways' PostgreSQL protocol, and their instance group. It never prints a secret, and it never replaces one that
# exists, because the data volumes keep the logins made with it (destroy.sh local --data removes both).
set -euo pipefail
# shellcheck source=deployment/lib.sh
source "$(dirname "$0")/lib.sh"
require_target "${1:-}"

if [[ -f "$SECRETS/.complete" ]]; then
    exit 0
fi
umask 077
mkdir -p "$STATE"
chmod 0700 "$STATE"
rm -rf "$SECRETS"
mkdir -p "$SECRETS"/{pg-reference,pg-config,gateway,money-trail,seaweedfs}
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

secret() {
    openssl rand -hex 24
}

# The passwords, each in the folder of the services that read it.
secret > "$SECRETS/pg-reference/superuser.password"
secret > "$SECRETS/pg-reference/sgc-apply.password"
secret > "$SECRETS/pg-reference/sgc-catalog.password"
secret > "$SECRETS/pg-reference/money-trail.password"
secret > "$SECRETS/pg-config/sgc-config.password"
secret > "$SECRETS/gateway/protocol-keystore.password"
secret > "$SECRETS/gateway/instance-group-keystore.password"
secret | cut -c1-20 > "$SECRETS/seaweedfs/access-key-id"
secret > "$SECRETS/seaweedfs/secret-access-key"
cp "$SECRETS/pg-reference/sgc-apply.password" "$SECRETS/pg-reference/sgc-catalog.password" "$SECRETS/gateway/"
cp "$SECRETS/pg-config/sgc-config.password" "$SECRETS/seaweedfs/access-key-id" "$SECRETS/seaweedfs/secret-access-key" \
    "$SECRETS/gateway/"
# Spring Boot reads the file of this name as the property (spring.config.import=configtree:).
cp "$SECRETS/pg-reference/money-trail.password" "$SECRETS/money-trail/spring.datasource.password"

# SeaweedFS's one identity, the gateways'.
printf '{"identities": [{"name": "gateway", "credentials": [{"accessKey": "%s", "secretKey": "%s"}], "actions": ["Admin", "Read", "Write", "List", "Tagging"]}]}\n' \
    "$(cat "$SECRETS/seaweedfs/access-key-id")" "$(cat "$SECRETS/seaweedfs/secret-access-key")" \
    > "$SECRETS/seaweedfs/s3.json"

# The deployment's certificate authority and its certificates.
openssl req -x509 -newkey rsa:3072 -nodes -days 365 -subj "/CN=semantic graph local CA" \
    -keyout "$work/ca.key" -out "$work/ca.pem" 2> /dev/null
certificate() {
    local name="$1" names="$2"
    openssl req -newkey rsa:3072 -nodes -subj "/CN=$name" -keyout "$work/$name.key" -out "$work/$name.csr" 2> /dev/null
    printf 'basicConstraints = CA:FALSE\nkeyUsage = digitalSignature, keyEncipherment\nextendedKeyUsage = serverAuth, clientAuth\nsubjectAltName = %s\n' \
        "$names" > "$work/$name.ext"
    openssl x509 -req -in "$work/$name.csr" -CA "$work/ca.pem" -CAkey "$work/ca.key" -CAcreateserial -days 365 \
        -extfile "$work/$name.ext" -out "$work/$name.pem" 2> /dev/null
}
certificate pg-reference "DNS:pg-reference"
cp "$work/pg-reference.pem" "$SECRETS/pg-reference/server.pem"
cp "$work/pg-reference.key" "$SECRETS/pg-reference/server.key"
certificate gateway "DNS:gw-1, DNS:gw-2, DNS:gw-3, DNS:localhost"
keystore() {
    openssl pkcs12 -export -name server -inkey "$work/gateway.key" -in "$work/gateway.pem" -certfile "$work/ca.pem" \
        -passout "file:$SECRETS/gateway/$1.password" -out "$work/$1.p12"
    base64 -w0 "$work/$1.p12" > "$SECRETS/gateway/$1.b64"
}
keystore protocol-keystore
keystore instance-group-keystore
for service in pg-reference gateway money-trail; do
    cp "$work/ca.pem" "$SECRETS/$service/ca.pem"
done
# The containers run as users of their own; the folder above keeps everybody else out.
chmod 0755 "$SECRETS"/*
chmod 0644 "$SECRETS"/*/*
touch "$SECRETS/.complete"
log "Generated the secrets of the local deployment in $SECRETS (values not shown)."
