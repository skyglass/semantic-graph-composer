package net.skycomposer.semanticgraph.spring.bdd;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/** Runs the scenarios of {@code spring-boot-configurer} against the auto-configuration (ADR-13). */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/persistence/requirements/configure-the-semantic-graph-in-a-spring-boot-application")
@ExcludeTags("pending")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.spring.bdd")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class SpringBootCucumberTest {
}
