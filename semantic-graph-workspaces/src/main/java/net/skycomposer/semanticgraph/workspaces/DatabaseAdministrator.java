package net.skycomposer.semanticgraph.workspaces;

/** What the provisioner does in the database behind the gateway, as its administrator; every step may run again. */
public interface DatabaseAdministrator {
    /**
     * Creates the workspace's role unless it exists: a login without a password, a member of the group whose members
     * log in only with a token.
     *
     * @param workspace the workspace
     */
    void ensureRole(WorkspaceName workspace);

    /** @param workspace creates its schema, owned by its role, unless it exists */
    void ensureSchema(WorkspaceName workspace);

    /**
     * Grants the gateway's apply login the use of the workspace's schema, sets its role's search path, keeps the role
     * in the token group, and removes a password an earlier version gave it.
     *
     * @param workspace the workspace
     */
    void ensureGrants(WorkspaceName workspace);
}
