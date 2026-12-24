package net.skycomposer.semanticgraph.studio;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The studio's settings; secrets come from the environment, never from a file of the repository.
 *
 * @param gatewayUrl        the gateway's JDBC URL a workspace's application connects to
 * @param applicationDomain the domain under which a workspace's application gets its address, such as
 *                          {@code apps.studio.example}
 * @param keycloak          the realm the studio logs people in with
 * @param database          the database administrator's connection of the provisioner
 * @param cluster           the namespaces of the gateway and the ingress in the cluster
 * @param gate              the gate of the workspaces' addresses
 */
@ConfigurationProperties("studio")
public record StudioSettings(String gatewayUrl, String applicationDomain, Keycloak keycloak, Database database,
        Cluster cluster, Gate gate) {
    /**
     * @param issuer              the realm's issuer, as the browser reaches it and as its tokens name it
     * @param realmUrl            the realm's address as the studio reaches it, for its keys and tokens
     * @param server              Keycloak's address as the studio reaches it, for the provisioner's admin calls
     * @param realm               the realm's name
     * @param clientId            the studio's own client
     * @param clientSecret        its secret
     * @param provisionerClientId the provisioner's client
     * @param provisionerSecret   its secret
     */
    public record Keycloak(String issuer, String realmUrl, String server, String realm, String clientId,
            String clientSecret, String provisionerClientId, String provisionerSecret) {
        @Override
        public String toString() {
            return "Keycloak[issuer=" + this.issuer + ", realmUrl=" + this.realmUrl + ", clientId=" + this.clientId
                    + "]";
        }
    }

    /**
     * @param url        the JDBC URL of the database behind the gateway
     * @param user       the database administrator
     * @param password   their password
     * @param applyLogin the gateway's apply login
     * @param tokenGroup the group role whose members log in only with a token
     */
    public record Database(String url, String user, String password, String applyLogin, String tokenGroup) {
        @Override
        public String toString() {
            return "Database[url=" + this.url + ", user=" + this.user + "]";
        }
    }

    /**
     * @param gatewayNamespace the gateway's namespace
     * @param ingressNamespace the ingress controller's namespace
     */
    public record Cluster(String gatewayNamespace, String ingressNamespace) {
    }

    /**
     * @param studioUrl the studio's own address as the browser reaches it, such as {@code https://studio.example}
     * @param scheme    the scheme of the workspaces' addresses: {@code https}, or {@code http} in tests without TLS
     */
    public record Gate(String studioUrl, String scheme) {
        /** The workspaces' addresses use HTTPS unless a setting says otherwise. */
        public Gate {
            scheme = scheme == null || scheme.isBlank() ? "https" : scheme;
        }

        /** @return whether the gate's cookie is sent over HTTPS only, with the {@code __Host-} prefix */
        public boolean secure() {
            return !"http".equals(this.scheme);
        }
    }
}
