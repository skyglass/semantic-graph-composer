package net.skycomposer.semanticgraph.workspaces;

/** What the provisioner does in the cluster; every step may run again and changes nothing that is already right. */
public interface Cluster {
    /** @param workspace creates its namespace, unless it exists */
    void ensureNamespace(WorkspaceName workspace);

    /**
     * @param workspace the workspace
     * @param quota     its resource quota and the limit range of its containers
     */
    void ensureQuota(WorkspaceName workspace, WorkspaceQuota quota);

    /** @param workspace its network policy: in only from the ingress controller, out only to the gateway and DNS */
    void ensureNetworkPolicy(WorkspaceName workspace);

    /**
     * @param workspace the workspace
     * @return whether its namespace keeps its client
     */
    boolean hasClient(WorkspaceName workspace);

    /**
     * @param workspace the workspace
     * @param client    the client its namespace keeps
     */
    void keepClient(WorkspaceName workspace, WorkspaceClient client);

    /** @param workspace removes the Secret {@code workspace-login} an earlier version kept with a password, if any */
    void removePasswordLogin(WorkspaceName workspace);
}
