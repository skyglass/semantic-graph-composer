package net.skycomposer.moneytrail.gateway;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/** Runs the scenarios of the demo that are not pending through a real gateway; those of the build run in its tests. */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("doc/specification")
@ExcludeTags({"pending", "build", "database-only"})
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.moneytrail.gateway")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty, message:target/cucumber/gateway.ndjson")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class FollowTheMoneyCucumberIT {
}
