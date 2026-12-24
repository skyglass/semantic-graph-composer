package net.skycomposer.semanticgraph.workspaces;

/**
 * Turns one workspace request into its client in the identity provider, its schema and role behind the gateway, and
 * its namespace in the cluster, which keeps the client its application logs in with. Every step checks what exists
 * before it creates anything, so a provisioning that stopped after any step is finished by the next run, and a run over
 * a complete workspace changes nothing; a run over a workspace of an earlier version removes its password
 * (ADR-26, ADR-27).
 */
public final class WorkspaceProvisioner {
    private final DatabaseAdministrator database;
    private final Cluster cluster;
    private final IdentityProvider identity;
    private final WorkspaceQuota quota;
    private final String gatewayUrl;

    /**
     * @param database   the database behind the gateway, as its administrator
     * @param cluster    the cluster
     * @param identity   the identity provider
     * @param quota      the quota of every workspace
     * @param gatewayUrl the JDBC URL of the gateway, which the workspace's client names
     */
    public WorkspaceProvisioner(final DatabaseAdministrator database, final Cluster cluster,
            final IdentityProvider identity, final WorkspaceQuota quota, final String gatewayUrl) {
        this.database = database;
        this.cluster = cluster;
        this.identity = identity;
        this.quota = quota;
        this.gatewayUrl = gatewayUrl;
    }

    /**
     * Provisions the workspace, or finishes its provisioning.
     *
     * @param slug the workspace's name
     * @return the workspace's name
     */
    // [impl -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    // [impl -> dsn~one-kubernetes-namespace-per-workspace~1]
    public WorkspaceName provision(final String slug) {
        final WorkspaceName workspace = new WorkspaceName(slug);
        this.identity.ensureClient(workspace);
        this.database.ensureRole(workspace);
        this.database.ensureSchema(workspace);
        this.database.ensureGrants(workspace);
        this.cluster.ensureNamespace(workspace);
        this.cluster.ensureQuota(workspace, this.quota);
        this.cluster.ensureNetworkPolicy(workspace);
        // Without reading the namespace's Secrets first (narrow-the-studios-rights-on-secrets): a kept client stays.
        final WorkspaceClient client = this.identity.client(workspace);
        this.cluster.keepClient(workspace, new WorkspaceClient(client.clientId(), client.clientSecret(),
                client.tokenEndpoint(), this.gatewayUrl, workspace.schema()));
        this.cluster.removePasswordLogin(workspace);
        return workspace;
    }
}
