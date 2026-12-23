package net.skycomposer.semanticgraph.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccountRegistrarTest {
    private static final Person ADA = new Person("subject-ada", "ada@example.com");
    private static final Person ADA_TOO = new Person("subject-ada-too", "ada@example.org");
    private final InMemoryWorld world = new InMemoryWorld();
    private final AccountRegistrar registrar = new AccountRegistrar(this.world, new WorkspaceProvisioner(this.world,
            this.world, this.world, WorkspaceQuota.DEFAULT, "jdbc:sgc://gateway/semantic_graph"));

    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    @Test
    void givesAPersonAWorkspaceOfTheirOwnAtTheFirstLogin() {
        assertThat(this.registrar.register(ADA).slug()).isEqualTo("ada");
        assertThat(this.world.owners).containsEntry("ada", ADA.subject());
        assertThat(this.world.members.get("ada")).containsExactly(ADA.subject());
        assertThat(this.world.clientSecrets).containsOnlyKeys("ws-ada-app");
        assertThat(this.world.keptClients).containsOnlyKeys("ws-ada");
    }

    @Test
    void givesASecondPersonOfTheSameNameTheNextFreeName() {
        this.registrar.register(ADA);
        assertThat(this.registrar.register(ADA_TOO).slug()).isEqualTo("ada-2");
        assertThat(this.world.workspaceOwnedBy(ADA)).contains(new WorkspaceName("ada"));
        assertThat(this.world.members.get("ada")).containsExactly(ADA.subject());
    }

    @Test
    void createsNothingAtALaterLogin() {
        this.registrar.register(ADA);
        this.world.created.clear();
        assertThat(this.registrar.register(ADA).slug()).isEqualTo("ada");
        assertThat(this.world.created).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"group", "member", "client", "role"})
    void finishesARegistrationThatStopped(final String step) {
        this.world.stopAt = step;
        assertThatThrownBy(() -> this.registrar.register(ADA)).hasMessageStartingWith("stopped before");
        assertThat(this.registrar.register(ADA).slug()).isEqualTo("ada");
        assertThat(this.world.owners).containsOnlyKeys("ada");
        assertThat(this.world.keptClients).containsOnlyKeys("ws-ada");
    }

    @Test
    void refusesAnAddressWhoseNamesAreAllTaken() {
        for (int choice = 1; choice <= 999; choice++) {
            this.world.owners.put(WorkspaceName.fromEmail(ADA.email(), choice).slug(), "someone else");
        }
        assertThatThrownBy(() -> this.registrar.register(ADA)).hasMessageStartingWith("E-SGR-WSP-4");
    }
}
