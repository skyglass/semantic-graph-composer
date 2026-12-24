package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

import io.cucumber.java.AfterAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.studio.StudioApplication;
import net.skycomposer.semanticgraph.workspaces.AccountRegistrar;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The glue of {@code workspace-viewer}: the studio's admin UI, logged in to through Keycloak's login form. */
public class AdminUiSteps {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String STUDIO_CLIENT = "workspace-studio";
    private static ConfigurableApplicationContext studio;
    private static String address;
    private final Map<String, String> passwords = new HashMap<>();
    /** The browser of each person who logged in, with their session. */
    static final Map<String, AdminUiBrowser> BROWSERS = new java.util.concurrent.ConcurrentHashMap<>();
    private HttpResponse<String> answer;
    private HttpResponse<String> page;

    /** @return the studio's address, started once per JVM on the world's Keycloak, gateway, and cluster */
    static synchronized String studio() {
        return studio(freePort());
    }

    /**
     * @param port the studio's port, if it is not started yet
     * @return the studio's address, started once per JVM on the world's Keycloak, gateway, and cluster
     */
    static synchronized String studio(final int port) {
        if (studio == null) {
            final WorkspaceWorld world = WorkspaceWorld.get();
            address = "http://localhost:" + port;
            final String secret = world.keycloak.studioClient(STUDIO_CLIENT, address + "/login/oauth2/code/keycloak");
            final IdentityProvider identity = world.identity();
            final AccountRegistrar registrar = new AccountRegistrar(identity, world.provisioner());
            studio = new SpringApplicationBuilder(StudioApplication.class).initializers(context -> {
                ((GenericApplicationContext) context).registerBean(IdentityProvider.class, () -> identity);
                ((GenericApplicationContext) context).registerBean(AccountRegistrar.class, () -> registrar);
            }).properties(Map.of("server.port", String.valueOf(port), "studio.gateway-url", world.gateway.jdbcUrl(),
                    "studio.keycloak.issuer", LocalKeycloak.ISSUER, "studio.keycloak.realm-url", world.keycloak
                            .realm(), "studio.keycloak.client-id", STUDIO_CLIENT, "studio.keycloak.client-secret",
                    secret, "spring.main.banner-mode", "off", "studio.gate.studio-url", address, "studio.gate.scheme",
                    "http")).run();
        }
        return address;
    }

    /** Stops the studio; the world stops its own parts. */
    @AfterAll
    public static synchronized void stopTheStudio() {
        if (studio != null) {
            studio.close();
            studio = null;
        }
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static AdminUiBrowser browser() {
        return new AdminUiBrowser(WorkspaceWorld.get().keycloak.server());
    }

    @Given("{string} and {string} have signed up with Keycloak")
    public void bothSignedUp(final String first, final String second) {
        WorkspaceWorld.get().keycloak.signUp(first);
        WorkspaceWorld.get().keycloak.signUp(second);
    }

    @Given("{string} has logged in to the admin UI")
    @When("{string} logs in to the admin UI")
    public void logsIn(final String email) {
        final String password = this.passwords.computeIfAbsent(email, WorkspaceWorld.get().keycloak::password);
        final AdminUiBrowser browser = browser();
        this.answer = browser.logInAndOpenTheWorkspace(studio(), email, password);
        BROWSERS.put(email, browser);
    }

    // [at -> scn~workspaces.workspace-viewer-show-a-person-their-workspace-at-the-first-login~1]
    @Then("the admin UI shows the workspace {string} with the schema {string}, the namespace {string}, the role {string}, and the client {string}")
    public void showsTheWorkspace(final String workspace, final String schema, final String namespace,
            final String role, final String client) {
        assertThat(this.answer.statusCode()).as(this.answer.body()).isEqualTo(200);
        final JsonNode view = JSON.readTree(this.answer.body());
        assertThat(view.path("workspace").asString()).isEqualTo(workspace);
        assertThat(view.path("schema").asString()).isEqualTo(schema);
        assertThat(view.path("namespace").asString()).isEqualTo(namespace);
        assertThat(view.path("role").asString()).isEqualTo(role);
        assertThat(view.path("clientId").asString()).isEqualTo(client);
    }

    @Then("it shows the gateway's URL and the address the application gets once the studio is installed")
    public void showsTheAddresses() {
        final JsonNode view = JSON.readTree(this.answer.body());
        assertThat(view.path("gatewayUrl").asString()).isEqualTo(WorkspaceWorld.get().gateway.jdbcUrl());
        assertThat(view.path("applicationAddress").asString()).isEqualTo("https://" + view.path("workspace")
                .asString() + ".apps.studio.example");
        assertThat(view.path("applicationServed").asBoolean()).isFalse();
    }

    @Then("it shows no client secret")
    public void showsNoSecret() {
        final String secret = WorkspaceProvisionerSteps.keptClient(JSON.readTree(this.answer.body()).path("namespace")
                .asString()).clientSecret();
        assertThat(this.answer.body()).doesNotContain(secret).doesNotContainIgnoringCase("secret\"");
    }

    // [at -> scn~workspaces.workspace-viewer-show-each-person-only-their-own-workspace~1]
    @Then("the admin UI shows the workspace {string} and nothing of the workspace {string}")
    public void showsOnlyItsOwn(final String own, final String other) {
        assertThat(this.answer.statusCode()).isEqualTo(200);
        final JsonNode view = JSON.readTree(this.answer.body());
        assertThat(view.path("workspace").asString()).isEqualTo(own);
        assertThat(this.answer.body()).doesNotContain("ws_" + other).doesNotContain("ws-" + other + "-app");
    }

    @When("a request without a login asks the admin UI for its workspace")
    public void withoutALogin() {
        final AdminUiBrowser browser = browser();
        this.answer = browser.get(studio() + "/api/workspace");
        this.page = browser.get(studio() + "/");
    }

    // [at -> scn~workspaces.workspace-viewer-send-a-request-without-a-login-to-keycloak~1]
    @Then("the JSON answers 401, and the page sends the person to Keycloak's login")
    public void answers401() {
        assertThat(this.answer.statusCode()).isEqualTo(401);
        assertThat(this.page.statusCode()).isEqualTo(302);
        assertThat(this.page.headers().firstValue("Location").orElseThrow()).endsWith(
                "/oauth2/authorization/keycloak");
    }
}
