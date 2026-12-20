package net.skycomposer.semanticgraph.gateway.evolution;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
import io.cucumber.java.Scenario;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.change.ModelVersion;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.MigrationHistory;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;

/**
 * The steps of {@code migration-generator} through a real gateway: the migrations of two released models, applied with
 * Flyway through {@code sgc-jdbc}, with a row written at the first version, and the test kit's history replay.
 */
public class ModelEvolutionThroughTheGatewaySteps {
    private static final Attribute IDENTITY = new Attribute("customerId", Datatype.TEXT, true);

    private static GatewayEnvironment gateway;

    private Path classes;
    private URLClassLoader classPath;
    private SemanticModel released = SemanticModel.empty();
    private int migrations;
    private TestSchema schema;

    @BeforeAll
    public static void startTheGateway() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
    }

    /** Names the log of the gateway a failed scenario used, so its cause is one file away. */
    @After(order = Integer.MAX_VALUE)
    public void nameTheGatewayLog(final Scenario scenario) {
        if (scenario.isFailed()) {
            scenario.log("The log of the gateway this scenario used: " + gateway.log());
        }
    }

    @AfterAll
    public static void stopTheGateway() {
        GatewayEnvironment.release();
    }

    @Before
    public void aClassPath() throws IOException {
        this.classes = Files.createTempDirectory("classes");
        this.classPath = new URLClassLoader(new URL[] {this.classes.toUri().toURL()}, getClass().getClassLoader());
    }

    @After
    public void deleteTheClassPath() throws IOException {
        this.classPath.close();
        try (var files = Files.walk(this.classes)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    @Given("release {string} released the semantic model version {string} in which {string} has the attribute {string}")
    public void released(final String release, final String version, final String concept, final String attribute)
            throws IOException {
        release(version, customer(List.of(new Attribute(attribute, Datatype.TEXT, false))));
    }

    @Given("release {string} released the semantic model version {string} that adds {string} and deprecates {string}, replaced by {string}")
    public void releasedADeprecation(final String release, final String version, final String successor,
            final String member, final String replacedBy) throws IOException {
        release(version, customer(List.of(new Attribute(member, Datatype.TEXT, false, release, replacedBy),
                new Attribute(successor, Datatype.TEXT, false))));
    }

    @Given("the application wrote the customer {string} named {string} at version {string} through the gateway")
    public void wroteAtTheFirstVersion(final String customer, final String name, final String version) {
        this.schema = gateway.isolated("evolution");
        SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()), this.classPath,
                Optional.of("1"));
        rows().update("INSERT INTO customer (customer_id, name) VALUES (?, ?)", customer, name);
    }

    // [at -> scn~translation.migration-generator-keep-the-data-through-every-migration-through-the-gateway~1]
    @When("the application starts with version {string} through the gateway")
    public void startWithTheNewestVersion(final String version) {
        assertThat(SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                this.classPath).migrationsExecuted).isEqualTo(1);
    }

    @Then("the customer {string} has the name {string} and the full name {string}")
    public void hasBothNames(final String customer, final String name, final String fullName) {
        assertThat(rows().queryForMap("SELECT name, full_name FROM customer WHERE customer_id = ?", customer))
                .isEqualTo(Map.of("name", name, "full_name", fullName));
    }

    @Then("every migration replayed from an empty schema and from every earlier version gives the schema of version {string} and keeps the rows")
    public void replays(final String version) {
        assertThat(MigrationHistory.of(this.released, this.classPath).assertReplays(gateway)).containsExactly("0",
                "1");
    }

    private void release(final String version, final SemanticModel model) throws IOException {
        final ModelChange change = ModelChange.between(this.released, model);
        assertThat(change.refused()).isEmpty();
        final ModelVersion next = ModelVersion.parse(version);
        this.migrations++;
        final Path migration = this.classes.resolve("db/migration/semanticgraph/V" + this.migrations
                + "__semantic_graph_" + next.major() + "_" + next.minor() + ".sql");
        Files.createDirectories(migration.getParent());
        Files.writeString(migration, new PostgresqlDatabase().migration(change, next));
        this.released = model;
    }

    private JdbcTemplate rows() {
        return new JdbcTemplate(this.schema.dataSource());
    }

    private static SemanticModel customer(final List<Attribute> attributes) {
        return new SemanticModel("urn:example#", "ex", List.of(new Concept("Customer", "com.example.Customer",
                ConceptKind.AGGREGATE, "", "", List.of(), IDENTITY, attributes, List.of(), List.of(), false)),
                List.of());
    }
}
