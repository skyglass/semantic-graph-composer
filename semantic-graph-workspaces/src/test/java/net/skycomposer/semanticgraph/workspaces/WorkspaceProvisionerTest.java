package net.skycomposer.semanticgraph.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkspaceProvisionerTest {
    private static final List<String> STEPS = List.of("role", "schema", "grants", "namespace", "quota",
            "network policy", "password", "login");

    /** The database and the cluster in memory; a step listed in {@code stopAt} fails once, as a crash would. */
    private static final class World implements DatabaseAdministrator, Cluster {
        final Set<String> objects = new LinkedHashSet<>();
        final Map<String, String> passwords = new HashMap<>();
        final Map<String, WorkspaceLogin> logins = new HashMap<>();
        final List<String> created = new ArrayList<>();
        String stopAt;

        private void step(final String step, final WorkspaceName workspace) {
            if (step.equals(this.stopAt)) {
                this.stopAt = null;
                throw new IllegalStateException("stopped before " + step);
            }
            if (this.objects.add(workspace.slug() + ":" + step)) {
                this.created.add(step);
            }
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
        }

        @Override
        public void setPassword(final WorkspaceName workspace, final String password) {
            step("password", workspace);
            this.passwords.put(workspace.schema(), password);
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
        public boolean hasLogin(final WorkspaceName workspace) {
            return this.logins.containsKey(workspace.namespace());
        }

        @Override
        public void keepLogin(final WorkspaceName workspace, final WorkspaceLogin login) {
            step("login", workspace);
            this.logins.put(workspace.namespace(), login);
        }
    }

    private final World world = new World();
    private final WorkspaceProvisioner provisioner = new WorkspaceProvisioner(this.world, this.world,
            WorkspaceQuota.DEFAULT, "jdbc:sgc://gateway:8443/semantic_graph");

    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    // [utest -> dsn~one-kubernetes-namespace-per-workspace~1]
    @Test
    void provisionsEveryObjectOfAWorkspaceAndKeepsItsLoginInItsNamespace() {
        this.provisioner.provision("ada");
        assertThat(this.world.created).containsExactlyElementsOf(STEPS);
        final WorkspaceLogin login = this.world.logins.get("ws-ada");
        assertThat(login.user()).isEqualTo("ws_ada");
        assertThat(login.url()).isEqualTo("jdbc:sgc://gateway:8443/semantic_graph");
        assertThat(login.password()).isEqualTo(this.world.passwords.get("ws_ada")).matches("[0-9a-f]{48}");
        assertThat(login.toString()).doesNotContain(login.password());
    }

    @ParameterizedTest
    @ValueSource(strings = {"role", "schema", "grants", "namespace", "quota", "network policy", "password", "login"})
    void finishesAProvisioningThatStoppedBeforeAnyStep(final String step) {
        this.world.stopAt = step;
        assertThatThrownBy(() -> this.provisioner.provision("cy")).hasMessage("stopped before " + step);
        this.provisioner.provision("cy");
        assertThat(this.world.created).containsExactlyInAnyOrderElementsOf(STEPS);
        assertThat(this.world.logins.get("ws-cy").password()).isEqualTo(this.world.passwords.get("ws_cy"));
    }

    @Test
    void changesNothingWhenAWorkspaceIsComplete() {
        this.provisioner.provision("dan");
        final String password = this.world.passwords.get("ws_dan");
        this.world.created.clear();
        this.provisioner.provision("dan");
        assertThat(this.world.created).isEmpty();
        assertThat(this.world.passwords.get("ws_dan")).isEqualTo(password);
    }

    @Test
    void createsNothingForANameThatBreaksTheRules() {
        assertThatThrownBy(() -> this.provisioner.provision("Ada_1")).hasMessageStartingWith("E-SGR-WSP-1");
        assertThat(this.world.objects).isEmpty();
    }

    @Test
    void givesEveryWorkspaceItsOwnPassword() {
        this.provisioner.provision("ada");
        this.provisioner.provision("bob");
        assertThat(this.world.passwords.get("ws_ada")).isNotEqualTo(this.world.passwords.get("ws_bob"));
    }
}
