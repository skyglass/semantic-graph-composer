package net.skycomposer.semanticgraph.gateway.logs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClasspathResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.junit.platform.testkit.engine.EngineTestKit;

import io.cucumber.junit.platform.engine.Constants;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;

/**
 * Slow: a client's test and a scenario that fail on purpose, each against a gateway of its own, must name the log of
 * that gateway, which exists and holds the gateway's own output (keep-the-gateway-log-of-every-integration-test-class).
 */
// [itest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
class GatewayLogsOfFailingTestsIT {
    private static final Pattern NAMED = Pattern.compile("The log of the gateway this (?:test|scenario) used: (\\S+?\\.log)");

    @TempDir
    Path reports;

    @Test
    void namesTheGatewayLogInTheFailureOfAClientsTest() throws IOException {
        final EngineExecutionResults results = EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(FailingClientFixture.class))
                .configurationParameter(SemanticGraphExtension.GATEWAY_JAR, System.getProperty(
                        SemanticGraphExtension.GATEWAY_JAR)).execute();

        assertThat(results.testEvents().failed().count()).isEqualTo(1);
        final Throwable failure = results.testEvents().failed().stream().findFirst().orElseThrow()
                .getRequiredPayload(TestExecutionResult.class).getThrowable().orElseThrow();
        assertThat(failure).hasMessageContaining("a failure on purpose");
        assertNamesAGatewayLog(Arrays.stream(failure.getSuppressed()).map(Throwable::getMessage)
                .reduce("", String::concat), "FailingClientFixture");
    }

    @Test
    void namesTheGatewayLogInTheReportOfAFailedScenario() throws IOException {
        final Path report = this.reports.resolve("failing.ndjson");
        final EngineExecutionResults results = EngineTestKit.engine("cucumber")
                .selectors(selectClasspathResource("net/skycomposer/semanticgraph/gateway/logs/fails-on-purpose.feature"))
                .configurationParameter(Constants.GLUE_PROPERTY_NAME, "net.skycomposer.semanticgraph.gateway.logs.failing")
                .configurationParameter(Constants.PLUGIN_PROPERTY_NAME, "message:" + report)
                .configurationParameter(Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, "true").execute();

        assertThat(results.testEvents().failed().count()).isEqualTo(1);
        assertNamesAGatewayLog(Files.readString(report), "FailingScenarioSteps");
    }

    private static void assertNamesAGatewayLog(final String text, final String owner) throws IOException {
        final Matcher named = NAMED.matcher(text);
        assertThat(named.find()).as("the gateway's log named in: %s", text).isTrue();
        final Path log = Path.of(named.group(1));
        assertThat(log.getFileName().toString()).matches("gateway-\\d+-" + owner + "\\.log");
        assertThat(log).exists();
        assertThat(Files.size(log)).isPositive();
    }
}
