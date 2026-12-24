package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariDataSource;

import net.skycomposer.semanticgraph.model.NextStep;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/** The workspace client's tokens, its data source, and its pool (GH-81). */
class WorkspaceTokensTest {
    private HttpServer server;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger asked = new AtomicInteger();
    private volatile String body = token("first", 3600);
    private Instant now = Instant.parse("2026-12-24T10:00:00Z");

    @BeforeEach
    void startTheTokenEndpoint() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.createContext("/token", exchange -> {
            this.asked.incrementAndGet();
            final byte[] answer = this.body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(this.status.get(), answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        this.server.start();
    }

    @AfterEach
    void stopTheTokenEndpoint() {
        this.server.stop(0);
    }

    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    @Test
    void keepsATokenUntilShortlyBeforeItsExpiry() {
        final WorkspaceTokenSupplier tokens = tokens();
        assertThat(tokens.get()).isEqualTo("first");
        this.body = token("second", 3600);
        this.now = this.now.plusSeconds(3600 - 61);
        assertThat(tokens.get()).isEqualTo("first");
        this.now = this.now.plusSeconds(2);
        assertThat(tokens.get()).isEqualTo("second");
        assertThat(tokens.fetches()).isEqualTo(2);
        assertThat(tokens.lifetime()).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void renewsAShortTokenAQuarterOfItsLifetimeEarly() {
        this.body = token("short", 60);
        final WorkspaceTokenSupplier tokens = tokens();
        tokens.get();
        this.now = this.now.plusSeconds(44);
        tokens.get();
        this.now = this.now.plusSeconds(2);
        tokens.get();
        assertThat(this.asked).hasValue(2);
    }

    @Test
    void keepsARefusalOfTheClientForThirtySeconds() {
        this.status.set(401);
        this.body = "{\"error\":\"unauthorized_client\"}";
        final WorkspaceTokenSupplier tokens = tokens();
        assertThatThrownBy(tokens::get).isInstanceOfSatisfying(SemanticGraphException.class, refused -> {
            assertThat(refused.code()).isEqualTo("E-SGR-SPR-27");
            assertThat(refused.nextStep()).contains(NextStep.FIX_DEPLOYMENT);
            assertThat(refused.getMessage()).contains("ws-ada-app");
        });
        this.now = this.now.plusSeconds(29);
        assertThatThrownBy(tokens::get).hasMessageContaining("E-SGR-SPR-27");
        assertThat(this.asked).hasValue(1);
        this.status.set(200);
        this.body = token("again", 3600);
        this.now = this.now.plusSeconds(2);
        assertThat(tokens.get()).isEqualTo("again");
    }

    @Test
    void reportsAnEndpointThatDoesNotAnswer() {
        this.status.set(503);
        assertThatThrownBy(tokens()::get).isInstanceOfSatisfying(SemanticGraphException.class, refused -> {
            assertThat(refused.code()).isEqualTo("E-SGR-SPR-26");
            assertThat(refused.nextStep()).contains(NextStep.RETRY);
        });
        this.status.set(200);
        this.body = "{}";
        assertThatThrownBy(tokens()::get).hasMessageContaining("holds no token");
        this.server.stop(0);
        assertThatThrownBy(tokens()::get).hasMessageContaining("E-SGR-SPR-26").hasMessageContaining("does not answer");
    }

    @Test
    void neverShowsTheSecret() {
        assertThat(tokens().toString()).contains("ws-ada-app").doesNotContain("the-secret");
        assertThat(properties(null).toString()).contains("ws_ada").doesNotContain("the-secret");
    }

    @Test
    void turnsTheTokenEndpointsAnswersIntoSqlStates() {
        this.status.set(401);
        final GatewayTokenDataSource refused = new GatewayTokenDataSource("jdbc:sgc://localhost:1/db", "ws_ada",
                tokens());
        assertThatThrownBy(refused::getConnection).isInstanceOfSatisfying(SQLException.class, exception -> {
            assertThat(exception.getSQLState()).isEqualTo("28000");
            assertThat(exception.getCause()).isInstanceOf(SemanticGraphException.class);
        });
        this.status.set(503);
        assertThatThrownBy(new GatewayTokenDataSource("jdbc:sgc://localhost:1/db", "ws_ada", tokens())::getConnection)
                .isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getSQLState())
                        .isEqualTo("08001"));
        assertThatThrownBy(() -> refused.getConnection("someone", "password")).isInstanceOf(SQLException.class);
    }

    @Test
    void behavesAsAPlainDataSource() throws SQLException {
        final GatewayTokenDataSource source = new GatewayTokenDataSource("jdbc:sgc://localhost:1/db", "ws_ada",
                tokens());
        source.setLoginTimeout(7);
        source.setLogWriter(null);
        assertThat(source.getLoginTimeout()).isEqualTo(7);
        assertThat(source.getLogWriter()).isNull();
        assertThat(source.isWrapperFor(GatewayTokenDataSource.class)).isTrue();
        assertThat(source.unwrap(GatewayTokenDataSource.class)).isSameAs(source);
        assertThatThrownBy(() -> source.unwrap(String.class)).isInstanceOf(SQLException.class);
        assertThatThrownBy(source::getParentLogger).isInstanceOf(SQLException.class);
    }

    @Test
    void retiresAConnectionBeforeItsTokenExpires() {
        assertThat(SemanticGraphGatewayAutoConfiguration.lifetime(null, Duration.ofHours(1)))
                .isEqualTo(Duration.ofMinutes(55));
        assertThat(SemanticGraphGatewayAutoConfiguration.lifetime(null, Duration.ofSeconds(60)))
                .isEqualTo(Duration.ofSeconds(45));
        assertThat(SemanticGraphGatewayAutoConfiguration.lifetime(null, Duration.ofSeconds(20)))
                .isEqualTo(Duration.ofSeconds(30));
        assertThat(SemanticGraphGatewayAutoConfiguration.lifetime(Duration.ofMinutes(10), Duration.ofHours(1)))
                .isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void refusesToStartThePoolWithoutAToken() {
        this.status.set(401);
        assertThatThrownBy(() -> SemanticGraphGatewayAutoConfiguration.pool(properties(null), tokens()))
                .isInstanceOf(IllegalStateException.class).cause().isInstanceOfSatisfying(SQLException.class,
                        refused -> assertThat(refused.getSQLState()).isEqualTo("28000"));
    }

    @Test
    void refusesALifetimeNotBelowTheTokens() {
        assertThatThrownBy(() -> SemanticGraphGatewayAutoConfiguration.lifetime(Duration.ofHours(2), Duration
                .ofSeconds(60))).isInstanceOfSatisfying(SemanticGraphException.class, refused -> {
                    assertThat(refused.code()).isEqualTo("E-SGR-SPR-25");
                    assertThat(refused.nextStep()).contains(NextStep.FIX_DEPLOYMENT);
                });
    }

    @Test
    void configuresThePoolOnlyWhenTheClientIsSet() {
        final ApplicationContextRunner runner = new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(
                SemanticGraphGatewayAutoConfiguration.class));
        runner.run(context -> assertThat(context).doesNotHaveBean(HikariDataSource.class));
        runner.withPropertyValues("semantic-graph.gateway.url=jdbc:sgc://localhost:1/db",
                "semantic-graph.gateway.user=ws_ada", "semantic-graph.gateway.client-id=ws-ada-app",
                "semantic-graph.gateway.client-secret=the-secret", "semantic-graph.gateway.token-endpoint="
                        + endpoint(), "semantic-graph.gateway.maximum-pool-size=3").run(context -> {
                            final HikariDataSource pool = context.getBean(HikariDataSource.class);
                            assertThat(pool.getMaximumPoolSize()).isEqualTo(3);
                            assertThat(pool.getMaxLifetime()).isEqualTo(Duration.ofMinutes(55).toMillis());
                            assertThat(pool.getPoolName()).isEqualTo("semantic-graph-ws-ada-app");
                        });
    }

    private WorkspaceTokenSupplier tokens() {
        final Clock clock = new Clock() {
            @Override
            public Instant instant() {
                return WorkspaceTokensTest.this.now;
            }

            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(final java.time.ZoneId zone) {
                return this;
            }
        };
        return new WorkspaceTokenSupplier(HttpClient.newHttpClient(), clock, endpoint(), "ws-ada-app", "the-secret");
    }

    private GatewayClientProperties properties(final Duration lifetime) {
        return new GatewayClientProperties("jdbc:sgc://localhost:1/db", "ws_ada", "ws-ada-app", "the-secret",
                endpoint(), null, lifetime);
    }

    private String endpoint() {
        return "http://127.0.0.1:" + this.server.getAddress().getPort() + "/token";
    }

    private static String token(final String token, final int seconds) {
        return "{\"access_token\":\"" + token + "\",\"expires_in\":" + seconds + ",\"token_type\":\"Bearer\"}";
    }
}
