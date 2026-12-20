package net.skycomposer.semanticgraph.test.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Slow: starts a gateway of its own whose first port is taken, in the test kit's package, so it can hand out that port
 * ({@link GatewayEnvironment#withPorts}); the test kit must start it once more on new ports and say so in its log.
 */
// [itest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
class GatewayOnATakenPortIT {
    @Test
    void startsTheGatewayAgainOnNewPortsWhenAPortWasTaken() throws Exception {
        final Path jar = GatewayEnvironment.gatewayJar(System.getProperty(SemanticGraphExtension.GATEWAY_JAR));
        final AtomicBoolean handedOut = new AtomicBoolean();
        try (ServerSocket taken = new ServerSocket(0)) {
            final AutoCloseable restore = GatewayEnvironment.withPorts(
                    () -> handedOut.getAndSet(true) ? GatewayEnvironment.freePort() : taken.getLocalPort());
            try {
                final GatewayEnvironment gateway = GatewayEnvironment.acquire(jar, "GatewayOnATakenPortIT");
                try {
                    assertThat(Files.readString(gateway.log())).contains("starts the gateway again on new ports");
                    assertThat(new JdbcTemplate(gateway.isolated("taken").dataSource()).queryForObject("SELECT 1",
                            Integer.class)).isEqualTo(1);
                } finally {
                    GatewayEnvironment.release();
                }
            } finally {
                restore.close();
            }
        }
    }
}
