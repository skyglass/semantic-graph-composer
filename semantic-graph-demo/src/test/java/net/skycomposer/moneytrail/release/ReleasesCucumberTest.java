package net.skycomposer.moneytrail.release;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/** Runs the demo's scenarios of the build, on Money Trail's released models. */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("doc/specification")
@IncludeTags("build")
@ExcludeTags("pending")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.moneytrail.release")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty, message:target/cucumber/releases.ndjson")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class ReleasesCucumberTest {
}
