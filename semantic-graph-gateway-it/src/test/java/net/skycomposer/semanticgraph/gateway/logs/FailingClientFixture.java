package net.skycomposer.semanticgraph.gateway.logs;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/** A client's test that fails on purpose, run only by {@link GatewayLogsOfFailingTestsIT} through the JUnit test kit. */
@SemanticGraphTest(schema = "failing")
class FailingClientFixture {
    @Test
    void failsOnPurpose(final TestSchema schema) {
        assertThat(schema.schema()).as("a failure on purpose").isEmpty();
    }
}
