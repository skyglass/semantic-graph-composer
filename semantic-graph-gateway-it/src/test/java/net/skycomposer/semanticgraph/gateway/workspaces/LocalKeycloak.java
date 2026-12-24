package net.skycomposer.semanticgraph.gateway.workspaces;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import net.skycomposer.semanticgraph.workspaces.KeycloakIdentityProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keycloak for the account registrar's scenarios, in a container, the version the reference project pins, with the
 * studio's realm {@code workspaces} and its client {@code workspace-provisioner}. Every secret is generated for the run.
 */
final class LocalKeycloak implements AutoCloseable {
    static final String REALM = "workspaces";
    static final String PROVISIONER = "workspace-provisioner";
    /** The issuer the tokens name: Keycloak as the database reaches it on the shared network. */
    static final String ISSUER = "http://keycloak:8080/realms/" + REALM;
    private static final DockerImageName KEYCLOAK = DockerImageName.parse("quay.io/keycloak/keycloak:26.7.5");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String adminPassword = secret();
    private final String provisionerSecret = secret();
    private final HttpClient http = HttpClient.newHttpClient();
    private final GenericContainer<?> container;

    @SuppressWarnings("resource")
    LocalKeycloak(final org.testcontainers.containers.Network network) {
        // Tokens name the issuer the database reaches (keycloak:8080); every other answer names the address it was
        // asked at, so the host reaches Keycloak through the mapped port.
        this.container = new GenericContainer<>(KEYCLOAK).withCommand("start-dev").withExposedPorts(8080)
                .withNetwork(network).withNetworkAliases("keycloak")
                .withEnv(Map.of("KC_BOOTSTRAP_ADMIN_USERNAME", "admin", "KC_BOOTSTRAP_ADMIN_PASSWORD",
                        this.adminPassword, "KC_HOSTNAME", "http://keycloak:8080", "KC_HOSTNAME_BACKCHANNEL_DYNAMIC",
                        "true"))
                .waitingFor(Wait.forHttp("/realms/master").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)));
        this.container.start();
        admin("POST", "/admin/realms", Map.of("realm", REALM, "enabled", true, "registrationAllowed", true,
                "roles", Map.of("realm", List.of(Map.of("name", KeycloakIdentityProvider.ADMISSION_ROLE))),
                "clients", List.of(Map.of("clientId", PROVISIONER, "enabled", true, "publicClient", false, "secret",
                        this.provisionerSecret, "serviceAccountsEnabled", true, "standardFlowEnabled", false,
                        "directAccessGrantsEnabled", false)),
                "users", List.of(Map.of("username", "service-account-" + PROVISIONER, "enabled", true,
                        "serviceAccountClientId", PROVISIONER, "clientRoles", Map.of("realm-management", List.of(
                                "manage-clients", "manage-users", "view-users", "query-groups", "view-realm"))))), 201);
        // Added after the realm, so the realm keeps its default scopes.
        admin("POST", "/admin/realms/" + REALM + "/client-scopes", Map.of("name",
                KeycloakIdentityProvider.DATABASE_SCOPE, "protocol", "openid-connect", "attributes", Map.of(
                        "include.in.token.scope", "true", "display.on.consent.screen", "false")), 201);
    }

    /** @return Keycloak's address, through the mapped port */
    String server() {
        return "http://localhost:" + this.container.getMappedPort(8080);
    }

    /** @return the realm's address for the host, through the mapped port */
    String realm() {
        return server() + "/realms/" + REALM;
    }

    /**
     * @param client a confidential client of the realm
     * @param secret its secret
     * @return an access token it gets with its secret
     */
    String token(final String client, final String secret) {
        try {
            final HttpResponse<String> response = this.http.send(HttpRequest.newBuilder(URI.create(realm()
                    + "/protocol/openid-connect/token")).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials&client_id=" + encode(
                            client) + "&client_secret=" + encode(secret))).build(), HttpResponse.BodyHandlers
                                    .ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Keycloak gave " + client + " no token: " + response.statusCode());
            }
            return JSON.readTree(response.body()).path("access_token").asString();
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /** @return the provisioner's client secret, generated for this run */
    String provisionerSecret() {
        return this.provisionerSecret;
    }

    /**
     * Signs a person up, as Keycloak's registration page does.
     *
     * @param email their address
     * @return their subject
     */
    String signUp(final String email) {
        final HttpResponse<String> created = send("POST", "/admin/realms/" + REALM + "/users", Map.of("username",
                email, "email", email, "enabled", true, "emailVerified", true, "firstName", "Test", "lastName",
                "Person"));
        if (created.statusCode() == 409) {
            // Signed up in an earlier scenario of this run: Keycloak keeps one account per address.
            return get("/users?exact=true&email=" + encode(email)).path(0).path("id").asString();
        }
        if (created.statusCode() != 201) {
            throw new IllegalStateException("Keycloak did not sign up " + email + ": " + created.statusCode());
        }
        final String location = created.headers().firstValue("Location").orElseThrow();
        return location.substring(location.lastIndexOf('/') + 1);
    }

    /**
     * @param email a person who signed up
     * @return a password generated for this run, which the person logs in with
     */
    String password(final String email) {
        final String id = get("/users?exact=true&email=" + encode(email)).path(0).path("id").asString();
        final String password = secret();
        admin("PUT", "/admin/realms/" + REALM + "/users/" + id + "/reset-password", Map.of("type", "password",
                "value", password, "temporary", false), 204);
        return password;
    }

    /**
     * @param client      the studio's client
     * @param redirectUri the studio's login redirect
     * @return the client's secret, generated for this run
     */
    String studioClient(final String client, final String redirectUri) {
        final String secret = secret();
        post("/clients", Map.of("clientId", client, "enabled", true, "publicClient", false, "secret", secret,
                "standardFlowEnabled", true, "directAccessGrantsEnabled", false, "redirectUris", List.of(redirectUri),
                "attributes", Map.of("pkce.code.challenge.method", "S256")), 201);
        return secret;
    }

    /**
     * @param client  a client of the realm
     * @param changes the settings to change, such as {@code enabled} or {@code attributes}
     */
    @SuppressWarnings("unchecked")
    void changeClient(final String client, final Map<String, Object> changes) {
        final String id = get("/clients?clientId=" + encode(client)).path(0).path("id").asString();
        final Map<String, Object> representation = JSON.convertValue(get("/clients/" + id), Map.class);
        changes.forEach((name, value) -> {
            if (value instanceof Map<?, ?> nested && representation.get(name) instanceof Map<?, ?> existing) {
                final Map<String, Object> merged = new java.util.HashMap<>((Map<String, Object>) existing);
                merged.putAll((Map<String, Object>) nested);
                representation.put(name, merged);
            } else {
                representation.put(name, value);
            }
        });
        admin("PUT", "/admin/realms/" + REALM + "/clients/" + id, representation, 204);
    }

    /**
     * @param path an admin path of the realm, such as {@code /groups}
     * @return the answer, which must be 200
     */
    JsonNode get(final String path) {
        return admin("GET", "/admin/realms/" + REALM + path, null, 200);
    }

    /**
     * @param path   an admin path of the realm
     * @param body   the JSON body
     * @param status the expected status
     */
    void post(final String path, final Object body, final int status) {
        admin("POST", "/admin/realms/" + REALM + path, body, status);
    }

    /**
     * @param client a confidential client of the realm
     * @return the claims of an access token it gets with its secret
     */
    JsonNode tokenClaims(final String client) {
        final String id = get("/clients?clientId=" + encode(client)).path(0).path("id").asString();
        final String secret = get("/clients/" + id + "/client-secret").path("value").asString();
        return JSON.readTree(Base64.getUrlDecoder().decode(token(client, secret).split("\\.")[1]));
    }

    private JsonNode admin(final String method, final String path, final Object body, final int status) {
        final HttpResponse<String> response = send(method, path, body);
        if (response.statusCode() != status) {
            throw new IllegalStateException(method + " " + path + " answered " + response.statusCode() + ": "
                    + response.body());
        }
        return response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
    }

    private HttpResponse<String> send(final String method, final String path, final Object body) {
        try {
            final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(server() + path)).header(
                    "Authorization", "Bearer " + adminToken());
            if (body == null) {
                request.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(
                        JSON.writeValueAsString(body)));
            }
            return this.http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private String adminToken() throws IOException, InterruptedException {
        final HttpResponse<String> response = this.http.send(HttpRequest.newBuilder(URI.create(server()
                + "/realms/master/protocol/openid-connect/token")).header("Content-Type",
                        "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(
                                "grant_type=password&client_id=admin-cli&username=admin&password=" + encode(
                                        this.adminPassword))).build(), HttpResponse.BodyHandlers.ofString());
        return JSON.readTree(response.body()).path("access_token").asString();
    }

    private static String secret() {
        final byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        this.container.stop();
    }
}
