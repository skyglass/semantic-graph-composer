package net.skycomposer.semanticgraph.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkspaceProvisionerTest {
    private static final List<String> STEPS = List.of("client", "role", "schema", "grants", "namespace", "quota",
            "network policy", "kept client");
    private final InMemoryWorld world = new InMemoryWorld();
    private final WorkspaceProvisioner provisioner = new WorkspaceProvisioner(this.world, this.world, this.world,
            WorkspaceQuota.DEFAULT, "jdbc:sgc://gateway:8443/semantic_graph");

    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    // [utest -> dsn~one-kubernetes-namespace-per-workspace~1]
    @Test
    void provisionsEveryObjectOfAWorkspaceAndKeepsItsClientInItsNamespace() {
        this.provisioner.provision("ada");
        assertThat(this.world.created).containsExactlyElementsOf(STEPS);
        final WorkspaceClient kept = this.world.keptClients.get("ws-ada");
        assertThat(kept.clientId()).isEqualTo("ws-ada-app");
        assertThat(kept.clientSecret()).isEqualTo("secret-of-ada");
        assertThat(kept.role()).isEqualTo("ws_ada");
        assertThat(kept.gatewayUrl()).isEqualTo("jdbc:sgc://gateway:8443/semantic_graph");
        assertThat(kept.tokenEndpoint()).isEqualTo("https://login.example.com/token");
        assertThat(kept.toString()).doesNotContain(kept.clientSecret());
    }

    @ParameterizedTest
    @ValueSource(strings = {"client", "role", "schema", "grants", "namespace", "quota", "network policy",
            "kept client", "password login"})
    void finishesAProvisioningThatStoppedBeforeAnyStep(final String step) {
        this.world.stopAt = step;
        assertThatThrownBy(() -> this.provisioner.provision("cy")).hasMessage("stopped before " + step);
        this.provisioner.provision("cy");
        assertThat(this.world.created).containsExactlyInAnyOrderElementsOf(STEPS);
        assertThat(this.world.keptClients).containsKey("ws-cy");
    }

    @Test
    void changesNothingWhenAWorkspaceIsComplete() {
        this.provisioner.provision("dan");
        this.world.created.clear();
        this.provisioner.provision("dan");
        assertThat(this.world.created).isEmpty();
    }

    @Test
    void removesThePasswordOfAWorkspaceOfAnEarlierVersion() {
        this.world.passwordLogins.add("ws-eve");
        this.world.rolesWithPassword.add("ws_eve");
        this.provisioner.provision("eve");
        assertThat(this.world.passwordLogins).isEmpty();
        assertThat(this.world.rolesWithPassword).isEmpty();
        assertThat(this.world.keptClients).containsKey("ws-eve");
    }

    @Test
    void createsNothingForANameThatBreaksTheRules() {
        assertThatThrownBy(() -> this.provisioner.provision("Ada_1")).hasMessageStartingWith("E-SGR-WSP-1");
        assertThat(this.world.objects).isEmpty();
    }
}
