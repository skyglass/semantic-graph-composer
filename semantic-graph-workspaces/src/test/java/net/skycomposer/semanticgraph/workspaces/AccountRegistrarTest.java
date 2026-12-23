package net.skycomposer.semanticgraph.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccountRegistrarTest {
    private static final Person ADA = new Person("subject-ada", "ada@example.com");
    private static final Person ADA_TOO = new Person("subject-ada-too", "ada@example.org");

    /** Keycloak in memory: groups by slug with their owner, members, and clients; a step can stop once. */
    private static final class Realm implements IdentityProvider {
        final Map<String, String> owners = new HashMap<>();
        final Map<String, Set<String>> members = new HashMap<>();
        final Set<String> clients = new HashSet<>();
        final List<String> created = new ArrayList<>();
        String stopAt;

        private void step(final String step) {
            if (step.equals(this.stopAt)) {
                this.stopAt = null;
                throw new IllegalStateException("stopped before " + step);
            }
        }

        @Override
        public Optional<WorkspaceName> workspaceOwnedBy(final Person person) {
            return this.members.entrySet().stream().filter(group -> group.getValue().contains(person.subject())
                    && person.subject().equals(this.owners.get(group.getKey()))).map(group -> new WorkspaceName(
                            group.getKey())).findFirst();
        }

        @Override
        public boolean claim(final WorkspaceName workspace, final Person person) {
            if (!this.owners.containsKey(workspace.slug())) {
                step("group");
                this.owners.put(workspace.slug(), person.subject());
                this.created.add("group " + workspace.slug());
            }
            if (!person.subject().equals(this.owners.get(workspace.slug()))) {
                return false;
            }
            step("member");
            this.members.computeIfAbsent(workspace.slug(), slug -> new HashSet<>()).add(person.subject());
            return true;
        }

        @Override
        public void ensureClient(final WorkspaceName workspace) {
            if (this.clients.add("ws-" + workspace.slug() + "-app")) {
                this.created.add("client " + workspace.slug());
            }
        }
    }

    /** The database and the cluster, which only count what they provisioned. */
    private static final class Provisioned implements DatabaseAdministrator, Cluster {
        final Set<String> workspaces = new HashSet<>();
        boolean stop;

        @Override
        public void ensureRole(final WorkspaceName workspace) {
            if (this.stop) {
                this.stop = false;
                throw new IllegalStateException("stopped before the provisioning");
            }
        }

        @Override
        public void ensureSchema(final WorkspaceName workspace) {
            // nothing to record
        }

        @Override
        public void ensureGrants(final WorkspaceName workspace) {
            // nothing to record
        }

        @Override
        public void setPassword(final WorkspaceName workspace, final String password) {
            // nothing to record
        }

        @Override
        public void ensureNamespace(final WorkspaceName workspace) {
            // nothing to record
        }

        @Override
        public void ensureQuota(final WorkspaceName workspace, final WorkspaceQuota quota) {
            // nothing to record
        }

        @Override
        public void ensureNetworkPolicy(final WorkspaceName workspace) {
            this.workspaces.add(workspace.slug());
        }

        @Override
        public boolean hasLogin(final WorkspaceName workspace) {
            return true;
        }

        @Override
        public void keepLogin(final WorkspaceName workspace, final WorkspaceLogin login) {
            // nothing to record
        }
    }

    private final Realm realm = new Realm();
    private final Provisioned provisioned = new Provisioned();
    private final AccountRegistrar registrar = new AccountRegistrar(this.realm, new WorkspaceProvisioner(
            this.provisioned, this.provisioned, WorkspaceQuota.DEFAULT, "jdbc:sgc://gateway/semantic_graph"));

    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    @Test
    void givesAPersonAWorkspaceOfTheirOwnAtTheFirstLogin() {
        assertThat(this.registrar.register(ADA).slug()).isEqualTo("ada");
        assertThat(this.realm.owners).containsEntry("ada", ADA.subject());
        assertThat(this.realm.members.get("ada")).containsExactly(ADA.subject());
        assertThat(this.realm.clients).containsExactly("ws-ada-app");
        assertThat(this.provisioned.workspaces).containsExactly("ada");
    }

    @Test
    void givesASecondPersonOfTheSameNameTheNextFreeName() {
        this.registrar.register(ADA);
        assertThat(this.registrar.register(ADA_TOO).slug()).isEqualTo("ada-2");
        assertThat(this.realm.workspaceOwnedBy(ADA)).contains(new WorkspaceName("ada"));
        assertThat(this.realm.members.get("ada")).containsExactly(ADA.subject());
    }

    @Test
    void createsNothingAtALaterLogin() {
        this.registrar.register(ADA);
        this.realm.created.clear();
        assertThat(this.registrar.register(ADA).slug()).isEqualTo("ada");
        assertThat(this.realm.created).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"group", "member", "provisioning"})
    void finishesARegistrationThatStopped(final String step) {
        if ("provisioning".equals(step)) {
            this.provisioned.stop = true;
        } else {
            this.realm.stopAt = step;
        }
        assertThatThrownBy(() -> this.registrar.register(ADA)).hasMessageStartingWith("stopped before");
        assertThat(this.registrar.register(ADA).slug()).isEqualTo("ada");
        assertThat(this.realm.owners).containsOnlyKeys("ada");
        assertThat(this.realm.clients).containsExactly("ws-ada-app");
        assertThat(this.provisioned.workspaces).containsExactly("ada");
    }

    @Test
    void refusesAnAddressWhoseNamesAreAllTaken() {
        for (int choice = 1; choice <= 999; choice++) {
            this.realm.owners.put(WorkspaceName.fromEmail(ADA.email(), choice).slug(), "someone else");
        }
        assertThatThrownBy(() -> this.registrar.register(ADA)).hasMessageStartingWith("E-SGR-WSP-4");
    }
}
