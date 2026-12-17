package net.skycomposer.semanticgraph.gateway.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.flywaydb.core.api.output.MigrateResult;
import org.springframework.jdbc.core.JdbcTemplate;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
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
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The steps of {@code relational-schema-migrator} through a real gateway: the migration the build writes, applied with
 * Flyway through {@code sgc-jdbc} on a schema of each scenario's own, and a native query run on it.
 */
public class SchemaThroughTheGatewaySteps {
    private static GatewayEnvironment gateway;

    private final List<Concept> concepts = new ArrayList<>();
    private TestSchema schema;
    private Path classes;
    private URLClassLoader classPath;
    private MigrateResult migrated;
    private List<Map<String, Object>> answer;

    @BeforeAll
    public static void startTheGateway() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
    }

    @AfterAll
    public static void stopTheGateway() {
        GatewayEnvironment.release();
    }

    @Before
    public void anEmptySchemaAndClassPath() throws IOException {
        this.schema = gateway.isolated("migrator");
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

    @Given("the aggregate {string} with identity {string} and attribute {string} of type {string}")
    public void anAggregate(final String name, final String identity, final String attribute, final String type) {
        this.concepts.add(new Concept(name, "com.example." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(new Attribute(attribute, Datatype.valueOf(type),
                        false)), List.of(), List.of(), false));
    }

    @Given("the build wrote the migration of the semantic model")
    public void theMigration() throws IOException {
        final Path migration = this.classes.resolve("db/migration/semanticgraph/V1__semantic_graph_1_0.sql");
        Files.createDirectories(migration.getParent());
        Files.writeString(migration, new PostgresqlDatabase().migration(model()));
    }

    @Given("the application started through the gateway and wrote the customer {string} named {string}")
    public void startedAndWrote(final String customer, final String name) {
        start();
        rows().update("INSERT INTO customer (customer_id, full_name) VALUES (?, ?)", customer, name);
    }

    @Given("the native query {string} is {string}")
    public void aNativeQuery(final String name, final String sql) throws IOException {
        final Path query = this.classes.resolve("semanticgraph/queries/" + name + ".sql");
        Files.createDirectories(query.getParent());
        Files.writeString(query, sql);
    }

    // [at -> scn~persistence.relational-schema-migrator-applies-the-generated-migration-on-an-empty-schema~1]
    @When("the application starts through the gateway on an empty schema")
    public void startOnAnEmptySchema() {
        assertThat(rows().queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema = ?",
                Integer.class, this.schema.schema())).isZero();
        start();
    }

    // [at -> scn~persistence.relational-schema-migrator-changes-nothing-on-a-schema-that-has-the-migration~1]
    @When("the application starts through the gateway again")
    public void startAgain() {
        start();
    }

    // [at -> scn~persistence.relational-schema-migrator-runs-a-native-query-with-bound-parameters~1]
    @When("the application runs the native query {string} with {string} set to {string}")
    public void runTheNativeQuery(final String name, final String parameter, final String value) {
        final Thread thread = Thread.currentThread();
        final ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(this.classPath);
        try {
            this.answer = new SemanticGraphTemplate(rows(), new SemanticGraphTranslator(model(),
                    new PostgresqlDatabase(), Optional.of(this.schema.schema()), this.schema.graph()))
                    .nativeQuery(name, Map.of(parameter, value));
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Then("the table {string} has the columns {string} and {string}")
    public void theTable(final String table, final String first, final String second) {
        assertThat(rows().queryForList("SELECT column_name FROM information_schema.columns WHERE table_schema = ?"
                + " AND table_name = ? ORDER BY ordinal_position", String.class, this.schema.schema(), table))
                .containsExactly(first, second);
    }

    @Then("the history table {string} records the version {string}")
    public void theHistory(final String table, final String version) {
        assertThat(rows().queryForList("SELECT version FROM \"" + this.schema.schema() + "\".\"" + table
                + "\" WHERE success AND version IS NOT NULL", String.class)).containsExactly(version);
    }

    @Then("no migration is applied")
    public void noMigration() {
        assertThat(this.migrated.migrationsExecuted).isZero();
    }

    @Then("the customer {string} is still named {string}")
    public void stillNamed(final String customer, final String name) {
        assertThat(rows().queryForObject("SELECT full_name FROM customer WHERE customer_id = ?", String.class,
                customer)).isEqualTo(name);
    }

    @Then("the query answers the customer {string}")
    public void answers(final String customer) {
        assertThat(this.answer).containsExactly(Map.of("customer_id", customer));
    }

    private void start() {
        this.migrated = SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                this.classPath);
    }

    private JdbcTemplate rows() {
        return new JdbcTemplate(this.schema.dataSource());
    }

    private SemanticModel model() {
        return new SemanticModel("urn:example#", "ex", this.concepts, List.of());
    }
}
