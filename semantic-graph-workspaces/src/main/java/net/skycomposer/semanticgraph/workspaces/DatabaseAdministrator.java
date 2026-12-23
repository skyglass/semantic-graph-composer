package net.skycomposer.semanticgraph.workspaces;

/** What the provisioner does in the database behind the gateway, as its administrator; every step may run again. */
public interface DatabaseAdministrator {
    /** @param workspace creates its role, which may log in once it has a password, unless it exists */
    void ensureRole(WorkspaceName workspace);

    /** @param workspace creates its schema, owned by its role, unless it exists */
    void ensureSchema(WorkspaceName workspace);

    /** @param workspace grants the gateway's apply login the use of its schema, and sets its role's search path */
    void ensureGrants(WorkspaceName workspace);

    /**
     * @param workspace the workspace
     * @param password  the new password of its role
     */
    void setPassword(WorkspaceName workspace, String password);
}
