package net.skycomposer.semanticgraph.workspaces;

/**
 * What a workspace's application needs to log in to the gateway with its client's token, kept only in the Secret
 * {@code workspace-client} of its namespace (ADR-25, ADR-27): it gets a token for its client and sends it to the
 * gateway as the role's password.
 *
 * @param clientId      the workspace's client, {@code ws-<slug>-app}
 * @param clientSecret  its secret
 * @param tokenEndpoint where it gets its tokens
 * @param gatewayUrl    the JDBC URL of the gateway
 * @param role          the workspace's role, which its tokens name
 */
public record WorkspaceClient(String clientId, String clientSecret, String tokenEndpoint, String gatewayUrl,
        String role) {
    @Override
    public String toString() {
        return "WorkspaceClient[clientId=" + this.clientId + ", role=" + this.role + ", gatewayUrl=" + this.gatewayUrl
                + ", clientSecret=(kept in the namespace)]";
    }
}
