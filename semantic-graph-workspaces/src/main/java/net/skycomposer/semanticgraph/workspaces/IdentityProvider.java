package net.skycomposer.semanticgraph.workspaces;

import java.util.Optional;

/** What the account registrar does in the identity provider; every step may run again. */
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

    /** @param workspace creates its confidential client, whose tokens name its database role, unless it exists */
    void ensureClient(WorkspaceName workspace);
}
