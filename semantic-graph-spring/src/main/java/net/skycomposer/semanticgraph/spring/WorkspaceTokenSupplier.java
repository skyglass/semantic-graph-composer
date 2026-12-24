package net.skycomposer.semanticgraph.spring;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Gives {@code sgc-jdbc} a client-credentials token of the workspace's client for every login (its connection property
 * {@code sgc.tokenSupplier}), and keeps it until shortly before its expiry, so the token endpoint is asked once per
 * token, not once per connection (GH-81, K2). A refusal of the client is kept for a while, so a pool that keeps trying
 * does not ask Keycloak at every attempt (K6).
 */
public final class WorkspaceTokenSupplier implements Supplier<String> {
    /** How long before its expiry a kept token is replaced. */
    static final Duration RENEWAL_MARGIN = Duration.ofSeconds(60);
    /** How long a refusal of the client is kept. */
    static final Duration REFUSAL_KEPT = Duration.ofSeconds(30);
    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern EXPIRES_IN = Pattern.compile("\"expires_in\"\\s*:\\s*(\\d+)");
    private final HttpClient http;
    private final Clock clock;
    private final URI tokenEndpoint;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant renewAt = Instant.MIN;
    private Duration lifetime;
    private SemanticGraphException refusal;
    private Instant refusalUntil = Instant.MIN;
    private int fetches;

    /**
     * @param http          the HTTP client
     * @param clock         the clock
     * @param tokenEndpoint where the client gets its tokens
     * @param clientId      the client's ID
     * @param clientSecret  its secret
     */
    public WorkspaceTokenSupplier(final HttpClient http, final Clock clock, final String tokenEndpoint,
            final String clientId, final String clientSecret) {
        this.http = http;
        this.clock = clock;
        this.tokenEndpoint = URI.create(tokenEndpoint);
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /**
     * @return a token that is valid for at least {@link #RENEWAL_MARGIN}, or the one kept
     * @throws SemanticGraphException {@code E-SGR-SPR-26} when the token endpoint does not answer,
     *                                {@code E-SGR-SPR-27} when it refuses the client
     */
    @Override
    // [impl -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    public synchronized String get() {
        final Instant now = this.clock.instant();
        if (this.token != null && now.isBefore(this.renewAt)) {
            return this.token;
        }
        if (this.refusal != null && now.isBefore(this.refusalUntil)) {
            throw this.refusal;
        }
        final HttpResponse<String> answer = ask();
        this.fetches++;
        if (answer.statusCode() == 400 || answer.statusCode() == 401) {
            this.refusal = new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-27", "The token endpoint refused the "
                    + "client " + this.clientId + " (" + answer.statusCode() + "): it is disabled, or its secret changed.",
                    "Check the client in Keycloak and the Secret workspace-client the application reads its settings "
                            + "from; the application retries in " + REFUSAL_KEPT.toSeconds() + " seconds."));
            this.refusalUntil = now.plus(REFUSAL_KEPT);
            throw this.refusal;
        }
        if (answer.statusCode() != 200) {
            throw unreachable("it answered " + answer.statusCode(), null);
        }
        final Matcher token = ACCESS_TOKEN.matcher(answer.body());
        final Matcher expires = EXPIRES_IN.matcher(answer.body());
        if (!token.find() || !expires.find()) {
            throw unreachable("its answer holds no token", null);
        }
        this.refusal = null;
        this.token = token.group(1);
        this.lifetime = Duration.ofSeconds(Long.parseLong(expires.group(1)));
        final Duration margin = this.lifetime.compareTo(RENEWAL_MARGIN.multipliedBy(2)) > 0 ? RENEWAL_MARGIN
                : this.lifetime.dividedBy(4);
        this.renewAt = now.plus(this.lifetime).minus(margin);
        return this.token;
    }

    /** @return the lifetime of the client's tokens, from a token got now if none is kept yet */
    public synchronized Duration lifetime() {
        if (this.lifetime == null) {
            get();
        }
        return this.lifetime;
    }

    /** @return how many times the token endpoint was asked */
    public synchronized int fetches() {
        return this.fetches;
    }

    /** @return the client's ID */
    public String clientId() {
        return this.clientId;
    }

    private HttpResponse<String> ask() {
        final String basic = Base64.getEncoder().encodeToString((encode(this.clientId) + ":" + encode(
                this.clientSecret)).getBytes(StandardCharsets.UTF_8));
        try {
            return this.http.send(HttpRequest.newBuilder(this.tokenEndpoint).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Basic " + basic).header("Content-Type",
                            "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials")).build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (final IOException exception) {
            throw unreachable(exception.getClass().getSimpleName(), exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unreachable("the request was interrupted", exception);
        }
    }

    private SemanticGraphException unreachable(final String reason, final Throwable cause) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-26", "The token endpoint of the client "
                + this.clientId + " does not answer: " + reason + ".", "Check that Keycloak runs and the setting "
                        + "semantic-graph.gateway.token-endpoint; open connections go on, and a new one is tried "
                        + "again later."), cause);
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return "WorkspaceTokenSupplier[client=" + this.clientId + ", tokenEndpoint=" + this.tokenEndpoint + "]";
    }
}
