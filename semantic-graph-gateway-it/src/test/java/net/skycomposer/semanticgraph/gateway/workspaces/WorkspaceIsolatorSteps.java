package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

/** The glue of {@code workspace-isolator}: workspaces that log in to the gateway with their clients' tokens. */
public class WorkspaceIsolatorSteps {
    private DataSource application;
    private SQLException refusal;

    @Given("the application of the workspace {string} is connected to the gateway")
    public void connected(final String workspace) throws SQLException {
        WorkspaceProvisionerSteps.provision(workspace);
        // Another workspace with a table of its own.
        WorkspaceProvisionerSteps.provision("bob");
        try (Connection connection = WorkspaceProvisionerSteps.tokenLoginOf("ws-bob").getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS ws_bob.customer (name varchar(40))");
        }
        this.application = WorkspaceProvisionerSteps.tokenLoginOf(new WorkspaceName(workspace).namespace());
    }

    @When("it reads the table {string}")
    public void reads(final String table) {
        try (Connection connection = this.application.getConnection();
                Statement statement = connection.createStatement()) {
            statement.executeQuery("SELECT * FROM " + table).close();
        } catch (final SQLException refused) {
            this.refusal = refused;
        }
    }

    // [at -> scn~workspaces.workspace-isolator-refuse-another-schema-through-the-gateway~1]
    @Then("the gateway refuses the statement with a permission error")
    public void refused() {
        assertThat((Throwable) this.refusal).isNotNull().hasMessageContaining("permission denied");
    }
}
