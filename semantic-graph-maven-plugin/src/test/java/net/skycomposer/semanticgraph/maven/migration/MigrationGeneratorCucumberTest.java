package net.skycomposer.semanticgraph.maven.migration;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/** Runs the build's scenarios of {@code migration-generator}; the one through the gateway runs in its own suite. */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/translation/requirements/generate-the-migration-from-the-change-of-the-semantic-model")
@ExcludeTags({"pending", "gateway"})
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.maven.migration")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class MigrationGeneratorCucumberTest {
}
