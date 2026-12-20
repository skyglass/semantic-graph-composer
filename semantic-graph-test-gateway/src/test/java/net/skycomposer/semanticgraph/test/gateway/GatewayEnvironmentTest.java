package net.skycomposer.semanticgraph.test.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.GatewayEnded;

// [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
class GatewayEnvironmentTest {
    @TempDir
    Path directory;

    @Test
    void failsAGatewayThatEndsBeforeItIsReadyWithItsLastLogLinesAndItsLog() throws IOException {
        final Path log = this.directory.resolve("gateway-1-GatewayEnvironmentTest.log");
        Files.write(log, IntStream.rangeClosed(1, 50).mapToObj(line -> "line " + line).toList());
        final Process exited = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-version").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();

        final GatewayEnded ended = catchThrowableOfType(GatewayEnded.class,
                () -> GatewayEnvironment.awaitReady(exited, 1, log));

        assertThat(ended).isNotNull();
        assertThat(ended.getMessage()).startsWith("The gateway ended with 0 before it was ready. Its last 40 log lines:")
                .contains("line 11\n", "line 50", "The whole log: " + log).doesNotContain("line 10\n");
        assertThat(ended.portTaken()).isFalse();
    }

    @Test
    void tellsAGatewayThatEndedOnATakenPort() throws IOException {
        final Path log = this.directory.resolve("gateway.log");
        Files.write(log, List.of("Starting", "java.net.BindException: Address already in use"));

        assertThat(GatewayEnvironment.ended(1, log).portTaken()).isTrue();
        Files.write(log, List.of("Web server failed to start. Port 8080 was already in use."));
        assertThat(GatewayEnvironment.ended(1, log).portTaken()).isTrue();
        Files.write(log, List.of("E-SGC-1: something else"));
        assertThat(GatewayEnvironment.ended(1, log).portTaken()).isFalse();
    }
}
