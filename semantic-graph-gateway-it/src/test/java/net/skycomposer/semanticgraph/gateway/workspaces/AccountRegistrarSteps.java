package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.workspaces.AccountRegistrar;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.KeycloakIdentityProvider;
import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceClient;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;
import tools.jackson.databind.JsonNode;

/** The glue of {@code account-registrar}: Keycloak in a container, with the provisioner's gateway and cluster. */
public class AccountRegistrarSteps {
    private final Map<String, String> subjects = new HashMap<>();
    private final List<String> stoppedPeople = new ArrayList<>();
    private TreeSet<String> realmBefore;

    private static LocalKeycloak keycloak() {
        return WorkspaceWorld.get().keycloak;
    }

    private static IdentityProvider identity() {
        return WorkspaceWorld.get().identity();
    }

    private static AccountRegistrar registrar(final IdentityProvider identity) {
        final WorkspaceWorld world = WorkspaceWorld.get();
        return new AccountRegistrar(identity, world.provisioner(world.database(), world.workspaces(), identity));
    }

    private Person person(final String email) {
        return new Person(this.subjects.get(email), email);
    }

    @Given("{string} has signed up with Keycloak")
    public void signedUp(final String email) {
        this.subjects.put(email, keycloak().signUp(email));
    }

    @When("{string} logs in to the workspace studio for the first time")
    @When("{string} logs in to the workspace studio again")
    public void logsIn(final String email) {
        registrar(identity()).register(person(email));
    }

    @Given("{string} has the workspace {string}")
    public void hasTheWorkspace(final String email, final String slug) {
        signedUp(email);
        assertThat(registrar(identity()).register(person(email)).slug()).isEqualTo(slug);
        this.realmBefore = realm();
    }

    // [at -> scn~workspaces.account-registrar-register-an-account-at-the-first-login~1]
    // [at -> scn~workspaces.account-registrar-give-a-second-person-of-the-same-name-the-next-free-name~1]
    @Then("{string} is the owner and the only member of the group {string}")
    public void ownsTheGroup(final String email, final String path) {
        final JsonNode group = keycloak().get("/group-by-path" + path);
        assertThat(group.path("attributes").path("owner").path(0).asString()).isEqualTo(this.subjects.get(email));
        assertThat(keycloak().get("/groups/" + group.path("id").asString() + "/members")).extracting(member -> member
                .path("id").asString()).containsExactly(this.subjects.get(email));
    }

    @Then("the client {string} gives its tokens the database role {string}")
    public void theClientGivesTheRole(final String client, final String role) {
        final JsonNode claims = keycloak().tokenClaims(client);
        assertThat(claims.path(KeycloakIdentityProvider.DATABASE_ROLE).asString()).isEqualTo(role);
        assertThat(claims.path("scope").asString()).contains(KeycloakIdentityProvider.DATABASE_SCOPE);
    }

    @Then("the workspace {string} has the schema {string} and the namespace {string}")
    public void hasSchemaAndNamespace(final String slug, final String schema, final String namespace)
            throws SQLException {
        final WorkspaceProvisionerSteps provisioned = new WorkspaceProvisionerSteps();
        provisioned.theNamespaceKeepsTheClient(namespace, schema);
        provisioned.theSchemaExists(schema, schema);
        provisioned.theNamespaceHasItsPolicies(namespace);
        assertThat(new WorkspaceName(slug).schema()).isEqualTo(schema);
    }

    // [at -> scn~workspaces.account-registrar-create-nothing-at-a-later-login~1]
    @Then("{string} still owns only the workspace {string}")
    public void ownsOnly(final String email, final String slug) {
        assertThat(workspacesOf(email)).containsExactly("/" + KeycloakIdentityProvider.WORKSPACES + "/" + slug);
        assertThat(identity().workspaceOwnedBy(person(email))).contains(new WorkspaceName(slug));
    }

    @Then("no group or client of the realm changed")
    public void nothingChanged() {
        assertThat(realm()).isEqualTo(this.realmBefore);
    }

    @Given("the registration of {string} stopped after each of its steps in turn")
    public void stoppedAfterEachStep(final String email) {
        // Four stops, each of another person: before the group, after the group before its member (as a crash leaves
        // it), before the client, before the provisioning.
        for (int stop = 1; stop <= 4; stop++) {
            final String someone = email.replace("@", "+" + stop + "@");
            signedUp(someone);
            this.stoppedPeople.add(someone);
            final int stopAt = stop;
            if (stop == 2) {
                final String parent = keycloak().get("/group-by-path/" + KeycloakIdentityProvider.WORKSPACES)
                        .path("id").asString();
                keycloak().post("/groups/" + parent + "/children", Map.of("name", WorkspaceName.fromEmail(someone, 1)
                        .slug(), "attributes", Map.of("owner", List.of(this.subjects.get(someone)))), 201);
                continue;
            }
            assertThatThrownBy(() -> registrar(new Stopping(identity(), stopAt)).register(person(someone)))
                    .hasMessageContaining("stopped");
        }
    }

    @When("{string} logs in again each time")
    public void logsInAgainEachTime(final String email) {
        for (final String someone : this.stoppedPeople) {
            logsIn(someone);
        }
    }

    // [at -> scn~workspaces.account-registrar-finish-a-registration-that-stopped~1]
    @Then("each time {string} owns one workspace, with its client, its schema, and its namespace")
    public void eachTimeOneWorkspace(final String email) throws SQLException {
        assertThat(this.stoppedPeople).hasSize(4);
        for (final String someone : this.stoppedPeople) {
            final WorkspaceName workspace = WorkspaceName.fromEmail(someone, 1);
            ownsOnly(someone, workspace.slug());
            ownsTheGroup(someone, "/" + KeycloakIdentityProvider.WORKSPACES + "/" + workspace.slug());
            theClientGivesTheRole("ws-" + workspace.slug() + "-app", workspace.schema());
            hasSchemaAndNamespace(workspace.slug(), workspace.schema(), workspace.namespace());
        }
    }

    private List<String> workspacesOf(final String email) {
        final List<String> paths = new ArrayList<>();
        for (final JsonNode group : keycloak().get("/users/" + this.subjects.get(email) + "/groups")) {
            if (group.path("path").asString().startsWith("/" + KeycloakIdentityProvider.WORKSPACES + "/")) {
                paths.add(group.path("path").asString());
            }
        }
        return paths;
    }

    private static TreeSet<String> realm() {
        final TreeSet<String> objects = new TreeSet<>();
        final String parent = keycloak().get("/group-by-path/" + KeycloakIdentityProvider.WORKSPACES).path("id")
                .asString();
        for (final JsonNode group : keycloak().get("/groups/" + parent + "/children?max=1000")) {
            objects.add("group " + group.path("id").asString() + " " + group.path("name").asString());
        }
        for (final JsonNode client : keycloak().get("/clients?max=1000")) {
            objects.add("client " + client.path("id").asString() + " " + client.path("clientId").asString());
        }
        return objects;
    }

    /** Keycloak, stopped once before the given step: 1 the group, 3 the client, 4 the role (after the client). */
    private static final class Stopping implements IdentityProvider {
        private final IdentityProvider keycloak;
        private final int stopAt;

        Stopping(final IdentityProvider keycloak, final int stopAt) {
            this.keycloak = keycloak;
            this.stopAt = stopAt;
        }

        @Override
        public Optional<WorkspaceName> workspaceOwnedBy(final Person person) {
            return this.keycloak.workspaceOwnedBy(person);
        }

        @Override
        public boolean claim(final WorkspaceName workspace, final Person person) {
            if (this.stopAt == 1) {
                throw new IllegalStateException("stopped before the group");
            }
            return this.keycloak.claim(workspace, person);
        }

        @Override
        public WorkspaceClient client(final WorkspaceName workspace) {
            return this.keycloak.client(workspace);
        }

        @Override
        public void ensureClient(final WorkspaceName workspace) {
            if (this.stopAt == 3) {
                throw new IllegalStateException("stopped before the client");
            }
            this.keycloak.ensureClient(workspace);
            if (this.stopAt == 4) {
                throw new IllegalStateException("stopped before the provisioning");
            }
        }
    }
}
