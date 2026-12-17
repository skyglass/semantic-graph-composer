package net.skycomposer.semanticgraph.processor.bdd.asynchronous;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/** Runs the build's scenarios of {@code idempotent-asynchronous-writer}; those through the gateway run in its tests. */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/persistence/requirements/write-aggregates-asynchronously-with-idempotency-keys")
@ExcludeTags({ "pending", "gateway" })
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.processor.bdd.asynchronous")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class AsynchronousWritesCucumberTest {
}
