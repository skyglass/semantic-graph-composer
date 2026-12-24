package net.skycomposer.semanticgraph.spring;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import com.zaxxer.hikari.HikariDataSource;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * The data source of a workspace's application, when {@code semantic-graph.gateway.client-id} is set: a pool of token
 * logins through the gateway that retires each connection before its token expires (GH-81).
 */
@AutoConfiguration(beforeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@ConditionalOnClass(HikariDataSource.class)
@ConditionalOnProperty(name = "semantic-graph.gateway.client-id")
@EnableConfigurationProperties(GatewayClientProperties.class)
public class SemanticGraphGatewayAutoConfiguration {
    /** How long before its token's expiry a connection of a long-lived token is retired. */
    static final Duration RETIREMENT_MARGIN = Duration.ofMinutes(5);
    /** The shortest lifetime the pool keeps a connection. */
    static final Duration SHORTEST_LIFETIME = Duration.ofSeconds(30);

    /**
     * @param properties the client's settings
     * @return the pool of the application's connections
     */
    @Bean
    @ConditionalOnMissingBean(DataSource.class)
    public HikariDataSource semanticGraphGatewayDataSource(final GatewayClientProperties properties) {
        return pool(properties, new WorkspaceTokenSupplier(HttpClient.newHttpClient(), Clock.systemUTC(), properties
                .tokenEndpoint(), properties.clientId(), properties.clientSecret()));
    }

    /**
     * @param properties the client's settings
     * @param tokens     the client's tokens
     * @return the pool, its connections' lifetime below the token's
     * @throws SemanticGraphException {@code E-SGR-SPR-25} when a configured lifetime is not below the token's
     * @throws IllegalStateException  when no token can be got at the start, with the token endpoint's refusal as its
     *                                SQL cause ({@code 28000} or {@code 08001})
     */
    // [impl -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    public static HikariDataSource pool(final GatewayClientProperties properties, final WorkspaceTokenSupplier tokens) {
        final Duration token;
        try {
            token = tokens.lifetime();
        } catch (final SemanticGraphException refused) {
            throw new IllegalStateException(refused.getMessage(), GatewayTokenDataSource.sqlException(refused));
        }
        final Duration lifetime = lifetime(properties.maxLifetime(), token);
        final HikariDataSource pool = new HikariDataSource();
        pool.setPoolName("semantic-graph-" + properties.clientId());
        pool.setDataSource(new GatewayTokenDataSource(properties.url(), properties.user(), tokens));
        pool.setMaximumPoolSize(properties.maximumPoolSize());
        pool.setMaxLifetime(lifetime.toMillis());
        return pool;
    }

    /**
     * @param configured the configured lifetime, or null
     * @param token      the lifetime of the client's tokens
     * @return the lifetime of a connection: the configured one, or the token's minus a margin
     */
    static Duration lifetime(final Duration configured, final Duration token) {
        if (configured != null) {
            if (configured.compareTo(token) >= 0) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-25", "The pool's lifetime of a connection ("
                        + configured + ") is not below the lifetime of the client's tokens (" + token + "), so the "
                        + "gateway would end sessions under running transactions.", "Set "
                                + "semantic-graph.gateway.max-lifetime below " + token + ", or leave it unset."));
            }
            return configured;
        }
        final Duration margin = token.compareTo(RETIREMENT_MARGIN.multipliedBy(4)) >= 0 ? RETIREMENT_MARGIN
                : token.dividedBy(4);
        final Duration lifetime = token.minus(margin);
        return lifetime.compareTo(SHORTEST_LIFETIME) < 0 ? SHORTEST_LIFETIME : lifetime;
    }
}
