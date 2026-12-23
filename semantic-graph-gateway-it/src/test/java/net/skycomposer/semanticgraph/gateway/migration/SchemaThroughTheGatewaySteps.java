package net.skycomposer.semanticgraph.gateway.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.dao.DataAccessException;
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
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.NextStep;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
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
    private TestSchema application;
    private Path classes;
    private URLClassLoader classPath;
    private MigrateResult migrated;
    private List<Map<String, Object>> answer;
    private String migrationsGuard;
    private RuntimeException startFailure;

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

    @Given("the append-only aggregate {string} with identity {string} and attribute {string} of type {string}")
    public void anAppendOnlyAggregate(final String name, final String identity, final String attribute,
            final String type) {
        this.concepts.add(new Concept(name, "com.example." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(new Attribute(attribute, Datatype.valueOf(type),
                        false)), List.of(), List.of(), false, "", true));
    }

    @Given("the aggregate {string} with identity {string}, attribute {string} of type {string}, a version, and asynchronous writes")
    public void anAggregateWithAsynchronousWrites(final String name, final String identity, final String attribute,
            final String type) {
        this.concepts.add(new Concept(name, "com.example." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(new Attribute(attribute, Datatype.valueOf(type),
                        false), new Attribute("version", Datatype.BIGINT, true)), List.of(), List.of(), true,
                "version"));
    }

    @Given("the build wrote the migration of the semantic model at schema generation {int}")
    public void theMigrationOfAGeneration(final int generation) throws IOException {
        writeMigration("V1__semantic_graph_1_0.sql", new PostgresqlDatabase().migration(model(), generation));
    }

    @Given("the build wrote the next migration of the unchanged model")
    public void theNextMigration() throws IOException {
        final ModelChange change = ModelChange.between(model(), model());
        writeMigration("V2__semantic_graph_1_1.sql", String.join(";\n\n", new PostgresqlDatabase().schemaChange(change,
                Optional.empty(), 3, SqlDatabase.SCHEMA_GENERATION)) + ";\n");
    }

    @Given("the application started through the gateway")
    public void started() {
        start();
    }

    @Given("the application started through the gateway, and its repositories of schema generation 3 guarded the table")
    public void startedAndGuardedAtRuntime() {
        start();
        repositories(this.schema.dataSource()).schemaGeneration(3).guardVersions();
    }

    @Given("the migration login applied it through the gateway, and the application login {string} may only read and write the rows")
    public void migratedForAnApplicationLogin(final String login) {
        this.application = gateway.isolated(login);
        start();
        rows().execute("GRANT USAGE ON SCHEMA " + this.schema.schema() + " TO " + this.application.schema());
        rows().execute("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA " + this.schema.schema() + " TO "
                + this.application.schema());
    }

    // [at -> scn~persistence.relational-schema-migrator-starts-the-repositories-without-creating-the-guard~1]
    @When("the repositories of the application login {string} start")
    public void theApplicationLoginsRepositoriesStart(final String login) {
        startTheRepositories(() -> repositories(this.application.dataSource()).guardVersions());
    }

    // [at -> scn~persistence.relational-schema-migrator-refuses-to-start-without-the-version-guard~1]
    @When("the repositories start")
    public void theRepositoriesStart() {
        startTheRepositories(() -> repositories(this.schema.dataSource()).guardVersions());
    }

    // [at -> scn~persistence.relational-schema-migrator-keeps-the-guard-when-an-earlier-release-starts~1]
    @When("the repositories of schema generation {int} start")
    public void theRepositoriesOfAGenerationStart(final int generation) {
        startTheRepositories(() -> repositories(this.schema.dataSource()).schemaGeneration(generation)
                .guardVersions());
    }

    private void startTheRepositories(final Runnable start) {
        this.migrationsGuard = guardSource();
        try {
            start.run();
        } catch (final SemanticGraphException exception) {
            this.startFailure = exception;
        }
    }

    // [at -> scn~persistence.relational-schema-migrator-creates-the-version-guard-in-the-migration~1]
    // [at -> scn~persistence.relational-schema-migrator-migrates-a-schema-guarded-at-runtime~1]
    // [itest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Then("the table {string} has its version guard and its insert guard")
    public void theGuards(final String table) {
        assertThat(rows().queryForList("SELECT tgname FROM pg_trigger WHERE tgrelid = to_regclass(?) ORDER BY tgname",
                String.class, this.schema.schema() + "." + table)).containsExactly(table + "_insert_guard",
                        table + "_version_guard");
    }

    @Then("a write of the wallet {string} at version {int} over version {int} is refused with {string}")
    public void aStaleWriteIsRefused(final String wallet, final int written, final int stored, final String code) {
        rows().update("INSERT INTO wallet (wallet_id, balance, version) VALUES (?, 100, ?)", wallet, stored);
        assertThatThrownBy(() -> rows().update("UPDATE wallet SET version = ? WHERE wallet_id = ?", written, wallet))
                .isInstanceOf(DataAccessException.class).hasMessageContaining(code)
                // The caller learns what to do from the refusal the gateway passed on (tell-a-caller-what-to-do).
                .satisfies(refusal -> assertThat(NextStep.of(refusal)).contains(NextStep.FIND_AGAIN));
    }

    @Then("they start, and the guard is the migration's")
    public void startedWithTheMigrationsGuard() {
        assertThat(this.startFailure).isNull();
        theGuardIsTheMigrations();
    }

    @Then("the guard is the migration's")
    public void theGuardIsTheMigrations() {
        assertThat(this.startFailure).isNull();
        assertThat(this.migrationsGuard).contains("E-SGR-SQL-6");
        assertThat(guardSource()).isEqualTo(this.migrationsGuard);
        theGuards("wallet");
    }

    @Then("the start fails with {string} naming {string} and the migration to run")
    public void theStartFails(final String code, final String table) {
        assertThat(this.startFailure).isNotNull();
        assertThat(this.startFailure.getMessage()).contains(code, table, "migration");
    }

    @Then("the migration {string} is applied")
    public void theMigrationIsApplied(final String version) {
        assertThat(this.migrated.migrationsExecuted).isEqualTo(1);
        assertThat(this.migrated.targetSchemaVersion).isEqualTo(version);
    }

    private String guardSource() {
        return rows().queryForList("SELECT prosrc FROM pg_proc WHERE oid = to_regprocedure(?)", String.class,
                this.schema.schema() + ".semantic_graph_version_guard_1()").stream().findFirst().orElse("");
    }

    private SemanticGraphRepositories repositories(final javax.sql.DataSource dataSource) {
        return new SemanticGraphRepositories(dataSource, model(), new PostgresqlDatabase(),
                Optional.of(this.schema.schema()));
    }

    private void writeMigration(final String name, final String migration) throws IOException {
        final Path file = this.classes.resolve("db/migration/semanticgraph/" + name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, migration);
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

    // [at -> scn~persistence.relational-schema-migrator-grants-a-separate-application-login-only-inserts-and-reads-of-an-append-only-aggregate~1]
    // [itest -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    @When("the migration login applies it through the gateway for the application login {string}")
    public void migrateForTheApplicationLogin(final String login) {
        this.application = gateway.isolated(login);
        // The DBA's usual grants of a client of the schema: every change of every table its owner creates.
        rows().execute("GRANT USAGE ON SCHEMA " + this.schema.schema() + " TO " + this.application.schema());
        rows().execute("ALTER DEFAULT PRIVILEGES IN SCHEMA " + this.schema.schema()
                + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + this.application.schema());
        start();
        assertThat(SemanticGraphMigrations.grantAppendOnly(this.schema.dataSource(), this.application.schema(),
                model(), new PostgresqlDatabase(), Optional.of(this.schema.schema()))).isNotEmpty();
    }

    @Then("{string} may insert and read {string}, but not update or delete it")
    public void insertsAndReadsOnly(final String login, final String table) {
        assertThat(privileges(table)).containsExactly(true, true, false, false);
    }

    @Then("{string} may insert, read, update, and delete {string}")
    public void changesEverything(final String login, final String table) {
        assertThat(privileges(table)).containsExactly(true, true, true, true);
    }

    private List<Boolean> privileges(final String table) {
        final List<Boolean> granted = new ArrayList<>();
        for (final String privilege : List.of("INSERT", "SELECT", "UPDATE", "DELETE")) {
            granted.add(rows().queryForObject("SELECT has_table_privilege(?, ?, ?)", Boolean.class,
                    this.application.schema(), this.schema.schema() + "." + table, privilege));
        }
        return granted;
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
