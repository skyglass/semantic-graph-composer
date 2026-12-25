package net.skycomposer.semanticgraph.gateway.repository;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.AfterSuite;
import org.junit.platform.suite.api.BeforeSuite;
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/**
 * Runs the scenarios of {@code aggregate-repository} that hold on both connections once more, on PostgreSQL's own
 * driver straight to the database, with the same expected results (ADR-53).
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/persistence/requirements/persist-aggregates-through-the-gateway")
@IncludeTags("both-connections")
@ExcludeTags("pending")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.gateway.repository")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class AggregateRepositoryOnTheDatabaseCucumberIT {
    @BeforeSuite
    static void onTheDatabase() {
        System.setProperty(RepositoryThroughTheGatewaySteps.CONNECTION, "database");
    }

    @AfterSuite
    static void backToTheGateway() {
        System.clearProperty(RepositoryThroughTheGatewaySteps.CONNECTION);
    }
}
