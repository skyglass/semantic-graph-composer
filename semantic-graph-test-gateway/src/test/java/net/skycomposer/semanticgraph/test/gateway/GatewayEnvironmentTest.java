package net.skycomposer.semanticgraph.test.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.GatewayEnded;

// [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
class GatewayEnvironmentTest {
    /** The credential variables of the usual cloud SDK lookup; their names only, never a value. */
    private static final List<String> CREDENTIAL_VARIABLES = List.of("AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY", "AWS_SESSION_TOKEN", "AWS_PROFILE", "AWS_DEFAULT_PROFILE", "AWS_SDK_LOAD_CONFIG", "AWS_WEB_IDENTITY_TOKEN_FILE", "AWS_ROLE_ARN", "AWS_ROLE_SESSION_NAME", "AWS_CONTAINER_CREDENTIALS_FULL_URI", "AWS_CONTAINER_CREDENTIALS_RELATIVE_URI", "AWS_CONTAINER_AUTHORIZATION_TOKEN", "AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE");

    @TempDir
    Path directory;

    // [utest -> dsn~tests-never-load-cloud-credentials~1]
    @Test
    void startsTheGatewayWithAnEnvironmentOfItsOwnThatHasNoCloudCredentials() {
        final Path empty = this.directory.resolve("no-cloud-credentials");

        assertThat(GatewayEnvironment.gatewayProcessEnvironment(empty)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "AWS_CONFIG_FILE", empty.toString(), "AWS_SHARED_CREDENTIALS_FILE", empty.toString(),
                "AWS_EC2_METADATA_DISABLED", "true")).doesNotContainKeys(CREDENTIAL_VARIABLES.toArray(String[]::new));
        assertThat(GatewayEnvironment.noCloudCredentialProperties(empty)).containsExactlyInAnyOrder(
                "-Daws.configFile=" + empty, "-Daws.sharedCredentialsFile=" + empty, "-Daws.disableEc2Metadata=true");
    }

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
