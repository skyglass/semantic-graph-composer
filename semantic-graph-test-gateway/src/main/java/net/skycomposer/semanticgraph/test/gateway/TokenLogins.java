package net.skycomposer.semanticgraph.test.gateway;

import org.testcontainers.containers.Network;

/**
 * The token logins of a test gateway (log-a-workspace-in-with-its-clients-token): the roles of one group log in with an
 * OpenID token, which PostgreSQL 18's validator checks and maps to the role from one claim; every other role keeps
 * its password. One line of {@code pg_hba.conf} and one of {@code pg_ident.conf}, written when the database starts,
 * serve every role of the group.
 *
 * @param issuer      the issuer the tokens name, as the database reaches it on {@code network}, such as
 *                    {@code http://keycloak:8080/realms/workspaces}
 * @param realmUrl    the realm's address as the gateway, on the host, reaches it
 * @param network     the network the database shares with the identity provider
 * @param claim       the claim that names a token's role, such as {@code database_role}
 * @param group       the group role whose members log in with a token, such as {@code workspace_logins}
 * @param rolePattern the regular expression of the roles a token may name, such as {@code ws_[a-z0-9_]+}
 */
public record TokenLogins(String issuer, String realmUrl, Network network, String claim, String group,
        String rolePattern) {
    /** The scope a token needs to reach the database, as the gateway requires it. */
    public static final String DATABASE_SCOPE = "sgc-database";

    String hostBasedAuthentication() {
        return "local all all trust\n"
                + "hostssl all +" + this.group + " all oauth issuer=\"" + this.issuer + "\" scope=\"" + DATABASE_SCOPE
                + "\" map=tokens\n"
                + "hostssl all all all scram-sha-256\n"
                + "hostnossl all all all reject\n";
    }

    String identities() {
        return "tokens /^(" + this.rolePattern + ")$ \\1\n";
    }
}
