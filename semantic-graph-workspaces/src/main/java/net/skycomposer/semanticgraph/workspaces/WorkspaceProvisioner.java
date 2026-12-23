package net.skycomposer.semanticgraph.workspaces;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Turns one workspace request into its schema and role behind the gateway and its namespace in the cluster. Every step
 * checks what exists before it creates anything, so a provisioning that stopped after any step is finished by the next
 * run, and a run over a complete workspace changes nothing (ADR-26, ADR-27).
 */
public final class WorkspaceProvisioner {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final DatabaseAdministrator database;
    private final Cluster cluster;
    private final WorkspaceQuota quota;
    private final String gatewayUrl;

    /**
     * @param database   the database behind the gateway, as its administrator
     * @param cluster    the cluster
     * @param quota      the quota of every workspace
     * @param gatewayUrl the JDBC URL of the gateway, which the workspace's login names
     */
    public WorkspaceProvisioner(final DatabaseAdministrator database, final Cluster cluster, final WorkspaceQuota quota,
            final String gatewayUrl) {
        this.database = database;
        this.cluster = cluster;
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
        this.database.ensureRole(workspace);
        this.database.ensureSchema(workspace);
        this.database.ensureGrants(workspace);
        this.cluster.ensureNamespace(workspace);
        this.cluster.ensureQuota(workspace, this.quota);
        this.cluster.ensureNetworkPolicy(workspace);
        if (!this.cluster.hasLogin(workspace)) {
            // The password is set before it is kept: a stop between the two leaves no kept login without its password.
            final String password = HexFormat.of().formatHex(bytes());
            this.database.setPassword(workspace, password);
            this.cluster.keepLogin(workspace, new WorkspaceLogin(this.gatewayUrl, workspace.schema(), password));
        }
        return workspace;
    }

    private static byte[] bytes() {
        final byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
