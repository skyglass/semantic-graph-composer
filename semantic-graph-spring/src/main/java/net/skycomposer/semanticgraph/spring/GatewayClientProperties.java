package net.skycomposer.semanticgraph.spring;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The settings of a workspace application's token login through the gateway, {@code semantic-graph.gateway.*}, from
 * its namespace's Secret {@code workspace-client}; the library's data source logs in with them when {@code client-id}
 * is set.
 *
 * @param url             the gateway's JDBC URL
 * @param user            the workspace's database role
 * @param clientId        the workspace client's ID
 * @param clientSecret    its secret, from the environment only
 * @param tokenEndpoint   where the client gets its tokens
 * @param maximumPoolSize the pool's largest number of connections; 10 by default
 * @param maxLifetime     the pool's lifetime of a connection; from the token's lifetime when not set
 */
@ConfigurationProperties("semantic-graph.gateway")
public record GatewayClientProperties(String url, String user, String clientId, String clientSecret,
        String tokenEndpoint, Integer maximumPoolSize, Duration maxLifetime) {
    /** Applies the defaults. */
    public GatewayClientProperties {
        maximumPoolSize = maximumPoolSize == null ? 10 : maximumPoolSize;
    }

    @Override
    public String toString() {
        return "GatewayClientProperties[url=" + this.url + ", user=" + this.user + ", clientId=" + this.clientId
                + ", tokenEndpoint=" + this.tokenEndpoint + ", maximumPoolSize=" + this.maximumPoolSize
                + ", maxLifetime=" + this.maxLifetime + "]";
    }
}
