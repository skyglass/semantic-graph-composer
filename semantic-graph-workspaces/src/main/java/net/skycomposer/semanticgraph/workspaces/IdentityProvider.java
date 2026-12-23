package net.skycomposer.semanticgraph.workspaces;

import java.util.Optional;

/** What the account registrar and the provisioner do in the identity provider; every step may run again. */
public interface IdentityProvider {
    /**
     * @param person a person
     * @return the workspace whose group the person owns, if any
     */
    Optional<WorkspaceName> workspaceOwnedBy(Person person);

    /**
     * Claims a workspace's name for a person: creates its group, owned by the person, unless it exists, and makes the
     * person its member.
     *
     * @param workspace the workspace
     * @param person    the person
     * @return whether the person owns the group now; false when another person owns it
     */
    boolean claim(WorkspaceName workspace, Person person);

    /**
     * Creates the workspace's confidential client unless it exists, and keeps it right: its tokens name its database
     * role, carry the database's scope, and last one hour.
     *
     * @param workspace the workspace
     */
    void ensureClient(WorkspaceName workspace);

    /**
     * @param workspace the workspace
     * @return its client's ID and secret, and the endpoint of its tokens; the gateway's URL is empty
     */
    WorkspaceClient client(WorkspaceName workspace);
}
