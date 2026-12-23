package net.skycomposer.semanticgraph.gateway.workspaces;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PUBLISH_QUIET_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.ExcludeTags;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

/**
 * Runs the scenarios of {@code workspace-provisioner} and {@code account-registrar} on the real gateway, a local cluster,
 * and Keycloak (ADR-26, ADR-27).
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../doc/design/domain/workspaces/requirements/provision-a-workspace-for-every-registered-account")
@ExcludeTags("pending")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.gateway.workspaces")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class WorkspaceProvisionerCucumberIT {
}
