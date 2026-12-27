package net.skycomposer.semanticgraph.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The glue of {@code graph-schema-creator}: a database of the same server without Apache AGE, created and dropped by
 * the administrator, and a schema of the gateway's database, which has it.
 */
public class GraphSchemaCreatorSteps {
    private static final SemanticModel MODEL = new SemanticModel("urn:x#", "x", List.of(RepositoryModels.wallet()),
            List.of());

    private String withoutAge;
    private DataSource database;
    private Optional<String> schema = Optional.empty();
    private String graph;
    private SemanticGraphException refused;

    @After
    public void dropTheDatabaseWithoutAge() {
        if (this.withoutAge != null) {
            new JdbcTemplate(RepositoryThroughTheGatewaySteps.gateway().administrator()).execute(
                    "DROP DATABASE IF EXISTS " + this.withoutAge + " WITH (FORCE)");
        }
    }

    @Given("a database without the extension {string}")
    public void withoutTheExtension(final String extension) {
        this.withoutAge = "no_" + extension + "_" + UUID.randomUUID().toString().substring(0, 8).toLowerCase(Locale.ROOT);
        new JdbcTemplate(RepositoryThroughTheGatewaySteps.gateway().administrator()).execute("CREATE DATABASE "
                + this.withoutAge);
        this.database = RepositoryThroughTheGatewaySteps.gateway().administrator(this.withoutAge);
        this.graph = "x_graph";
    }

    @Given("the database behind the gateway with the extension {string}")
    public void withTheExtension(final String extension) {
        final TestSchema isolated = RepositoryThroughTheGatewaySteps.gateway().isolated("graph");
        this.database = isolated.postgresqlDataSource();
        this.schema = Optional.of(isolated.schema());
        this.graph = isolated.graph();
    }

    // [at -> scn~translation.graph-schema-creator-refuses-a-database-without-apache-age~1]
    @When("the application creates the property graph of its semantic model there")
    public void create() {
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> template().createGraphSchema());
    }

    // [at -> scn~translation.graph-schema-creator-creates-the-graph-once~1]
    @When("the application creates the property graph of its semantic model there twice")
    public void createTwice() {
        template().createGraphSchema();
        template().createGraphSchema();
    }

    @Then("the creation fails with {string} naming {string} and {string}")
    public void failsNaming(final String code, final String first, final String second) {
        assertThat(this.refused).as("the refusal").isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(first, second);
    }

    @Then("the graph has the vertex label of every aggregate of the model")
    public void hasTheLabels() {
        final List<String> labels = new JdbcTemplate(this.database).queryForList("SELECT l.name FROM ag_catalog.ag_label l"
                + " JOIN ag_catalog.ag_graph g ON l.graph = g.graphid WHERE g.name = ? AND l.kind = 'v'", String.class,
                this.graph);
        assertThat(labels).containsAll(MODEL.concepts().stream().map(Names::vertexLabel).toList());
    }

    private SemanticGraphTemplate template() {
        return new SemanticGraphTemplate(new JdbcTemplate(this.database), new SemanticGraphTranslator(MODEL,
                new PostgresqlDatabase(), this.schema, this.graph));
    }
}
