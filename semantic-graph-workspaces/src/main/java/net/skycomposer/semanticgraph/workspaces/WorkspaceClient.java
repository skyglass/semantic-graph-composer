package net.skycomposer.semanticgraph.workspaces;

/**
 * The login of a workspace's application through the gateway, kept only in the Secret {@code workspace-login} of its
 * namespace until the gateway's token login replaces it (ADR-27).
 *
 * @param url      the JDBC URL of the gateway
 * @param user     the workspace's role
 * @param password its generated password
 */
public record WorkspaceLogin(String url, String user, String password) {
    @Override
    public String toString() {
        return "WorkspaceLogin[url=" + this.url + ", user=" + this.user + ", password=(kept in the namespace)]";
    }
}
