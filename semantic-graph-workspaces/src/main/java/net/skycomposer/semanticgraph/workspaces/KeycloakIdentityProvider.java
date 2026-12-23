package net.skycomposer.semanticgraph.workspaces;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keycloak as the identity provider, through its admin REST API, logged in as the confidential client
 * {@code workspace-provisioner}, which may only manage clients and groups. A workspace's group is
 * {@code /workspaces/<slug>} with the attribute {@code owner}; its client is {@code ws-<slug>-app}, whose access tokens
 * carry the claim {@code database_role}.
 */
public final class KeycloakIdentityProvider implements IdentityProvider {
    /** The group of every workspace's group. */
    public static final String WORKSPACES = "workspaces";
    /** The claim of a workspace's tokens that names its database role. */
    public static final String DATABASE_ROLE = "database_role";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final String server;
    private final String realm;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant tokenExpiry = Instant.MIN;

    /**
     * @param server       Keycloak's address, such as {@code https://login.example.com}
     * @param realm        the studio's realm
     * @param clientId     the provisioner's client
     * @param clientSecret its secret, from the environment (ADR-25)
     */
    public KeycloakIdentityProvider(final String server, final String realm, final String clientId,
            final String clientSecret) {
        this.server = server.replaceAll("/+$", "");
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    @Override
    public Optional<WorkspaceName> workspaceOwnedBy(final Person person) {
        for (final JsonNode group : send("GET", "/users/" + encode(person.subject())
                + "/groups?briefRepresentation=false&max=100", null).body()) {
            final String path = group.path("path").asString("");
            if (path.startsWith("/" + WORKSPACES + "/") && person.subject().equals(owner(group))) {
                return Optional.of(new WorkspaceName(path.substring(WORKSPACES.length() + 2)));
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean claim(final WorkspaceName workspace, final Person person) {
        Optional<JsonNode> group = group("/" + WORKSPACES + "/" + workspace.slug());
        if (group.isEmpty()) {
            final String parent = workspacesGroup();
            final Answer created = send("POST", "/groups/" + parent + "/children", Map.of("name", workspace.slug(),
                    "attributes", Map.of("owner", List.of(person.subject()))));
            // 409: another registration created it at the same time; its owner decides.
            if (created.status() != 409) {
                created.expect(201);
            }
            group = group("/" + WORKSPACES + "/" + workspace.slug());
        }
        final JsonNode found = group.orElseThrow(() -> refused("the group of " + workspace.slug(), 404));
        if (!person.subject().equals(owner(found))) {
            return false;
        }
        send("PUT", "/users/" + encode(person.subject()) + "/groups/" + encode(found.path("id").asString()), null)
                .expect(204);
        return true;
    }

    @Override
    public void ensureClient(final WorkspaceName workspace) {
        final String client = "ws-" + workspace.slug() + "-app";
        if (!send("GET", "/clients?clientId=" + encode(client), null).expect(200).body().isEmpty()) {
            return;
        }
        final Answer created = send("POST", "/clients", Map.of("clientId", client, "enabled", true, "publicClient",
                false, "serviceAccountsEnabled", true, "standardFlowEnabled", false, "directAccessGrantsEnabled", false,
                "protocolMappers", List.of(Map.of("name", "database role", "protocol", "openid-connect",
                        "protocolMapper", "oidc-hardcoded-claim-mapper", "config", Map.of("claim.name", DATABASE_ROLE,
                                "claim.value", workspace.schema(), "jsonType.label", "String", "access.token.claim",
                                "true", "id.token.claim", "false", "userinfo.token.claim", "false")))));
        if (created.status() != 409) {
            created.expect(201);
        }
    }

    private String workspacesGroup() {
        final Optional<JsonNode> group = group("/" + WORKSPACES);
        if (group.isPresent()) {
            return group.get().path("id").asString();
        }
        final Answer created = send("POST", "/groups", Map.of("name", WORKSPACES));
        if (created.status() != 409) {
            created.expect(201);
        }
        return group("/" + WORKSPACES).orElseThrow(() -> refused("the group " + WORKSPACES, 404)).path("id")
                .asString();
    }

    private Optional<JsonNode> group(final String path) {
        final Answer answer = send("GET", "/group-by-path" + path, null);
        return answer.status() == 404 ? Optional.empty() : Optional.of(answer.expect(200).body());
    }

    private static String owner(final JsonNode group) {
        return group.path("attributes").path("owner").path(0).asString(null);
    }

    private record Answer(int status, JsonNode body, String what) {
        Answer expect(final int expected) {
            if (this.status != expected) {
                throw refused(this.what, this.status);
            }
            return this;
        }
    }

    private Answer send(final String method, final String path, final Object body) {
        final String what = method + " " + path.replaceAll("\\?.*", "");
        try {
            final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(this.server + "/admin/realms/"
                    + encode(this.realm) + path)).timeout(TIMEOUT).header("Authorization", "Bearer " + token());
            if (body == null) {
                request.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers
                        .ofString(JSON.writeValueAsString(body)));
            }
            final HttpResponse<String> response = this.http.send(request.build(), HttpResponse.BodyHandlers
                    .ofString());
            final String text = response.body();
            return new Answer(response.statusCode(), text == null || text.isBlank() ? JSON.createArrayNode()
                    : JSON.readTree(text), what);
        } catch (final IOException exception) {
            throw new SemanticGraphException(message(what, exception.getMessage()), exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SemanticGraphException(message(what, "interrupted"), exception);
        }
    }

    private synchronized String token() throws IOException, InterruptedException {
        if (Instant.now().isBefore(this.tokenExpiry)) {
            return this.token;
        }
        final String form = "grant_type=client_credentials&client_id=" + encode(this.clientId) + "&client_secret="
                + encode(this.clientSecret);
        final HttpResponse<String> response = this.http.send(HttpRequest.newBuilder(URI.create(this.server
                + "/realms/" + encode(this.realm) + "/protocol/openid-connect/token")).timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers
                        .ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw refused("the provisioner's login", response.statusCode());
        }
        final JsonNode answer = JSON.readTree(response.body());
        this.token = answer.path("access_token").asString();
        this.tokenExpiry = Instant.now().plusSeconds(Math.max(0, answer.path("expires_in").asLong(60) - 10));
        return this.token;
    }

    private static SemanticGraphException refused(final String what, final int status) {
        return new SemanticGraphException(message(what, "HTTP " + status));
    }

    private static String message(final String what, final String answer) {
        return ErrorMessage.of("E-SGR-WSP-5", "Keycloak refused " + what + ": " + answer + ".", "Check that the "
                + "client workspace-provisioner may manage clients and groups of the realm, and that its secret is "
                + "current, then let the person log in again; the registration finishes what it started.");
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
