package net.skycomposer.semanticgraph.workspaces;

/**
 * What the application of one workspace may use of the cluster.
 *
 * @param requestedCpu    the CPU its pods may request together, such as {@code 1}
 * @param requestedMemory the memory its pods may request together, such as {@code 1Gi}
 * @param cpuLimit        the CPU its pods may use together
 * @param memoryLimit     the memory its pods may use together
 * @param pods            how many pods it may run
 */
public record WorkspaceQuota(String requestedCpu, String requestedMemory, String cpuLimit, String memoryLimit, int pods) {
    /** The default of a workspace: requests 1 CPU and 1 GiB, limits 2 CPU and 2 GiB, at most 10 pods. */
    public static final WorkspaceQuota DEFAULT = new WorkspaceQuota("1", "1Gi", "2", "2Gi", 10);
}
