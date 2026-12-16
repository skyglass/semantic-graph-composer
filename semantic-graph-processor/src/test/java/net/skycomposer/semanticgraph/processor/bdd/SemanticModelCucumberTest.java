package net.skycomposer.semanticgraph.processor.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/**
 * Runs the scenarios of the semantic-model context that the processor proves, against the processor the way a client
 * application's build runs it (ADR-13). Scenarios tagged {@code @pending} are left out.
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories({
        "../doc/design/domain/semantic-model/requirements/describe-the-domain-with-semantic-annotations",
        "../doc/design/domain/semantic-model/requirements/publish-the-semantic-model-as-an-ontology" })
@ExcludeTags("pending")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.processor.bdd")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class SemanticModelCucumberTest {
}
