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
 * Runs the scenarios of the workspaces ({@code workspace-provisioner}, {@code account-registrar},
 * {@code workspace-isolator}, {@code workspace-viewer}, {@code workspace-application}) on the real gateway with token logins, Keycloak, and a local cluster (ADR-26, ADR-27), in
 * the Failsafe execution {@code token-logins}.
 */
@Suite
@IncludeEngines("cucumber")
@SelectDirectories({"../doc/design/domain/workspaces/requirements/provision-a-workspace-for-every-registered-account",
        "../doc/design/domain/workspaces/requirements/keep-every-workspace-to-its-own-account",
        "../doc/design/domain/workspaces/requirements/show-a-person-their-workspace",
        "../doc/design/domain/workspaces/requirements/keep-a-workspace-applications-connections-alive"})
@ExcludeTags({"pending", "installed-studio"})
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "net.skycomposer.semanticgraph.gateway.workspaces")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty")
@ConfigurationParameter(key = PLUGIN_PUBLISH_QUIET_PROPERTY_NAME, value = "true")
class WorkspacesCucumberIT {
}
