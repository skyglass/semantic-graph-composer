package net.skycomposer.semanticgraph.workspaces;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Gives a person a workspace of their own at their first login: the group they own, the workspace's client, and its
 * schema and namespace. A later login finds the workspace and changes nothing; a registration that stopped after any
 * step is finished by the next login.
 */
public final class AccountRegistrar {
    private static final int CHOICES = 999;
    private final IdentityProvider identity;
    private final WorkspaceProvisioner provisioner;

    /**
     * @param identity    the identity provider
     * @param provisioner the workspace provisioner
     */
    public AccountRegistrar(final IdentityProvider identity, final WorkspaceProvisioner provisioner) {
        this.identity = identity;
        this.provisioner = provisioner;
    }

    /**
     * Registers the person's account, or finishes its registration.
     *
     * @param person the person who logged in
     * @return the person's workspace
     */
    // [impl -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    public WorkspaceName register(final Person person) {
        final WorkspaceName workspace = this.identity.workspaceOwnedBy(person).orElseGet(() -> claimAName(person));
        this.identity.ensureClient(workspace);
        this.provisioner.provision(workspace.slug());
        return workspace;
    }

    private WorkspaceName claimAName(final Person person) {
        for (int choice = 1; choice <= CHOICES; choice++) {
            final WorkspaceName candidate = WorkspaceName.fromEmail(person.email(), choice);
            if (this.identity.claim(candidate, person)) {
                return candidate;
            }
        }
        throw new SemanticGraphException(ErrorMessage.of("E-SGR-WSP-4", "Every workspace name from the address "
                + person.email() + " is taken.", "Register with another e-mail address."));
    }
}
