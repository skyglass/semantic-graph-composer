package net.skycomposer.semanticgraph.gateway.repository;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/** Runs the scenarios of {@code graph-schema-creator} on a real gateway and the database behind it. */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/translation/requirements/translate-the-semantic-model-into-a-property-graph/graph-schema-creator")
@ExcludeTags("pending")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.gateway.repository")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class GraphSchemaCreatorCucumberIT {
}
