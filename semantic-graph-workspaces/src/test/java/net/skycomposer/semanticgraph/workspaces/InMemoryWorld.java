package net.skycomposer.semanticgraph.workspaces;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Keycloak, the database, and the cluster in memory, for the unit tests of the provisioner and the registrar. Every
 * object is counted when it is created; {@link #stopAt} names a step that fails once, as a crash would stop it.
 */
final class InMemoryWorld implements IdentityProvider, DatabaseAdministrator, Cluster {
    final Map<String, String> owners = new HashMap<>();
    final Map<String, Set<String>> members = new HashMap<>();
    final Map<String, String> clientSecrets = new HashMap<>();
    final Set<String> objects = new LinkedHashSet<>();
    final List<String> created = new ArrayList<>();
    final Map<String, WorkspaceClient> keptClients = new HashMap<>();
    final Set<String> passwordLogins = new HashSet<>();
    final Set<String> rolesWithPassword = new HashSet<>();
    String stopAt;

    private void stopIfAsked(final String step) {
        if (step.equals(this.stopAt)) {
            this.stopAt = null;
            throw new IllegalStateException("stopped before " + step);
        }
    }

    private void step(final String step, final WorkspaceName workspace) {
        stopIfAsked(step);
        if (this.objects.add(workspace.slug() + ":" + step)) {
            this.created.add(step);
        }
    }

    @Override
    public Optional<WorkspaceName> workspaceOwnedBy(final Person person) {
        return this.members.entrySet().stream().filter(group -> group.getValue().contains(person.subject())
                && person.subject().equals(this.owners.get(group.getKey()))).map(group -> new WorkspaceName(group
                        .getKey())).findFirst();
    }

    @Override
    public boolean claim(final WorkspaceName workspace, final Person person) {
        if (!this.owners.containsKey(workspace.slug())) {
            stopIfAsked("group");
            this.owners.put(workspace.slug(), person.subject());
            this.created.add("group");
        }
        if (!person.subject().equals(this.owners.get(workspace.slug()))) {
            return false;
        }
        stopIfAsked("member");
        this.members.computeIfAbsent(workspace.slug(), slug -> new HashSet<>()).add(person.subject());
        return true;
    }

    @Override
    public void ensureClient(final WorkspaceName workspace) {
        step("client", workspace);
        this.clientSecrets.putIfAbsent("ws-" + workspace.slug() + "-app", "secret-of-" + workspace.slug());
    }

    @Override
    public WorkspaceClient client(final WorkspaceName workspace) {
        final String id = "ws-" + workspace.slug() + "-app";
        return new WorkspaceClient(id, this.clientSecrets.get(id), "https://login.example.com/token", "",
                workspace.schema());
    }

    @Override
    public void ensureRole(final WorkspaceName workspace) {
        step("role", workspace);
    }

    @Override
    public void ensureSchema(final WorkspaceName workspace) {
        step("schema", workspace);
    }

    @Override
    public void ensureGrants(final WorkspaceName workspace) {
        step("grants", workspace);
        this.rolesWithPassword.remove(workspace.schema());
    }

    @Override
    public void ensureNamespace(final WorkspaceName workspace) {
        step("namespace", workspace);
    }

    @Override
    public void ensureQuota(final WorkspaceName workspace, final WorkspaceQuota quota) {
        step("quota", workspace);
    }

    @Override
    public void ensureNetworkPolicy(final WorkspaceName workspace) {
        step("network policy", workspace);
    }

    @Override
    public boolean hasClient(final WorkspaceName workspace) {
        return this.keptClients.containsKey(workspace.namespace());
    }

    @Override
    public void keepClient(final WorkspaceName workspace, final WorkspaceClient client) {
        step("kept client", workspace);
        this.keptClients.put(workspace.namespace(), client);
    }

    @Override
    public void removePasswordLogin(final WorkspaceName workspace) {
        stopIfAsked("password login");
        if (this.passwordLogins.remove(workspace.namespace())) {
            this.created.add("removed password login");
        }
    }
}
