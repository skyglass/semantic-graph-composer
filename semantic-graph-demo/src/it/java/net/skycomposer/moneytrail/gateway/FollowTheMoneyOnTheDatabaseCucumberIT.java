package net.skycomposer.moneytrail.gateway;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.AfterSuite;
import org.junit.platform.suite.api.BeforeSuite;
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/**
 * Money Trail's scenarios once more on PostgreSQL's own driver straight to the database behind the gateway, without
 * those of the gateway's own behaviour (ADR-53): only the daily build runs it
 * ({@code run-the-driving-example-on-the-databases-own-driver}).
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("doc/specification")
@ExcludeTags({"pending", "build", "gateway-only"})
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.moneytrail.gateway")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class FollowTheMoneyOnTheDatabaseCucumberIT {
    @BeforeSuite
    static void onTheDatabase() {
        System.setProperty(MoneyTrailConnection.PROPERTY, "database");
    }

    @AfterSuite
    static void backToTheGateway() {
        System.clearProperty(MoneyTrailConnection.PROPERTY);
    }
}
