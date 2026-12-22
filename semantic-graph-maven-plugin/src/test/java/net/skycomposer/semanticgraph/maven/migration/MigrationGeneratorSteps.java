package net.skycomposer.semanticgraph.maven.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.nio.charset.StandardCharsets;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.maven.DeprecatedUses;
import net.skycomposer.semanticgraph.maven.ModelReleaseException;
import net.skycomposer.semanticgraph.maven.ModelReleases;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ChangeKind;
import net.skycomposer.semanticgraph.model.owl.TurtleWriter;
import org.flywaydb.core.internal.resolver.ChecksumCalculator;
import org.flywaydb.core.internal.resource.StringResource;

/**
 * The build's steps of {@code migration-generator}: a temporary project whose sources keep the released models and
 * migrations, released again with a compiled semantic model built in the steps.
 */
public class MigrationGeneratorSteps {
    private static final Attribute IDENTITY = new Attribute("customerId", Datatype.TEXT, true);
    private static final String MIGRATIONS = "db/migration/semanticgraph/";
    private static final String RELEASES = "META-INF/semantic-graph/releases/";

    private Path project;
    private String concept = "Customer";
    private boolean appendOnly;
    private String version = "";
    private List<Attribute> attributes = new ArrayList<>();
    private ModelReleases.Outcome outcome;
    private ModelReleaseException refused;
    private String applied;

    @Before
    public void aTemporaryProject() throws IOException {
        this.project = Files.createTempDirectory("project");
    }

    @After
    public void deleteTheProject() throws IOException {
        try (Stream<Path> files = Files.walk(this.project)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    @Given("release {string} released the semantic model version {string} in which {string} has the attribute {string}")
    public void released(final String release, final String version, final String concept, final String attribute) {
        this.attributes = new ArrayList<>(List.of(new Attribute(attribute, Datatype.TEXT, false)));
        assertThat(releases(release).release(model()).version()).hasValueSatisfying(
                released -> assertThat(released).hasToString(version));
    }

    @Given("release {string} released the semantic model version {string} in which the append-only {string} has the attribute {string}")
    public void releasedAppendOnly(final String release, final String version, final String concept,
            final String attribute) {
        this.concept = concept;
        this.appendOnly = true;
        released(release, version, concept, attribute);
    }

    @Given("release {string} released the semantic model version {string} in which {string} is deprecated for removal")
    public void releasedDeprecated(final String release, final String version, final String member) {
        released(String.valueOf(Integer.parseInt(release) - 1), "1.0", "Customer", member.split("\\.")[1]);
        this.attributes = new ArrayList<>(List.of(new Attribute("name", Datatype.TEXT, false, release, "")));
        assertThat(releases(release).release(model()).version()).hasValueSatisfying(
                released -> assertThat(released).hasToString(version));
    }

    @Given("release {string} deprecated {string} for removal and its class {string} still reads it")
    public void deprecatedAndStillUsed(final String release, final String member, final String client)
            throws IOException {
        final String name = member.split("\\.")[1];
        released("1", "1.0", "Customer", name);
        this.attributes = new ArrayList<>(List.of(new Attribute(name, Datatype.TEXT, false, release, "")));
        final String simple = client.substring(client.lastIndexOf('.') + 1);
        compile(Map.of("Customer", """
                package com.example;

                public class Customer {
                    @Deprecated(since = "%s", forRemoval = true)
                    protected String %s;
                }
                """.formatted(release, name), simple, """
                package com.example;

                public class %s {
                    @SuppressWarnings("removal")
                    public String owner(final Customer customer) {
                        return customer.%s;
                    }
                }
                """.formatted(simple, name)));
        assertThat(releases(release).release(model(), uses()).version()).hasValueSatisfying(
                version -> assertThat(version).hasToString("1.1"));
    }

    @Given("release {string} no longer reads it")
    public void noLongerUsed(final String release) throws IOException {
        try (Stream<Path> files = Files.walk(classes())) {
            for (final Path file : files.filter(path -> path.toString().endsWith("Report.class")).toList()) {
                Files.delete(file);
            }
        }
        assertThat(uses()).isEmpty();
        assertThat(releases(release).release(model(), uses()).kind()).isEqualTo(ChangeKind.UNCHANGED);
    }

    @Given("release {string} released the semantic model version {string} in which {string} has the attribute {string} with the values {string} and {string}")
    public void releasedAnEnumeration(final String release, final String version, final String concept,
            final String attribute, final String first, final String second) {
        releasedAnEnumeration(release, version, attribute, List.of(first, second));
    }

    @Given("release {string} released the semantic model version {string} in which {string} has the attribute {string} with the values {string}, {string}, and {string}")
    public void releasedAnEnumeration(final String release, final String version, final String concept,
            final String attribute, final String first, final String second, final String third) {
        releasedAnEnumeration(release, version, attribute, List.of(first, second, third));
    }

    private void releasedAnEnumeration(final String release, final String version, final String attribute,
            final List<String> values) {
        this.attributes = new ArrayList<>(List.of(new Attribute(attribute, Datatype.TEXT, false).withValues(values)));
        assertThat(releases(release).release(model()).version()).hasValueSatisfying(
                released -> assertThat(released).hasToString(version));
    }

    @Given("the compiled semantic model adds the value {string} to {string}")
    public void addsAValue(final String value, final String member) {
        final Attribute attribute = enumeration(member);
        final List<String> values = new ArrayList<>(attribute.values());
        values.add(value);
        this.attributes.set(this.attributes.indexOf(attribute), attribute.withValues(values));
    }

    @Given("the compiled semantic model removes the value {string} from {string}")
    public void removesAValue(final String value, final String member) {
        final Attribute attribute = enumeration(member);
        this.attributes.set(this.attributes.indexOf(attribute), attribute.withValues(attribute.values().stream()
                .filter(candidate -> !candidate.equals(value)).toList()));
    }

    @Given("release {string} deprecated the value {string} of {string}")
    public void deprecatedAValue(final String release, final String value, final String member) {
        final Attribute attribute = enumeration(member);
        this.attributes.set(this.attributes.indexOf(attribute), new Attribute(attribute.name(), attribute.type(),
                attribute.required(), "", "", attribute.values(), List.of(value)));
        assertThat(releases(release).release(model()).kind()).isEqualTo(ChangeKind.COMPATIBLE);
    }

    private Attribute enumeration(final String member) {
        final String name = member.substring(member.indexOf('.') + 1);
        return this.attributes.stream().filter(attribute -> attribute.name().equals(name)).findFirst().orElseThrow();
    }

    @Given("the compiled semantic model adds the attribute {string} to {string}")
    public void addsAnAttribute(final String attribute, final String concept) {
        this.attributes.add(new Attribute(attribute, Datatype.TEXT, false));
    }

    @Given("the compiled semantic model gives {string} the aggregate version {string}")
    public void addsTheVersion(final String concept, final String version) {
        this.attributes.add(new Attribute(version, Datatype.BIGINT, false));
        this.version = version;
    }

    @Given("the compiled semantic model adds the required attribute {string} to {string}")
    public void addsARequiredAttribute(final String attribute, final String concept) {
        this.attributes.add(new Attribute(attribute, Datatype.TEXT, true));
    }

    @Given("the compiled semantic model adds {string} and deprecates {string} for removal since {string}, replaced by {string}")
    public void deprecates(final String successor, final String member, final String since, final String replacedBy) {
        this.attributes = new ArrayList<>(List.of(new Attribute(member, Datatype.TEXT, false, since, replacedBy),
                new Attribute(successor, Datatype.TEXT, false)));
    }

    @Given("the compiled semantic model adds {string} to {string} and deprecates {string} for removal since {string}, replaced by {string}")
    public void addsAndDeprecates(final String successor, final String concept, final String member,
            final String since, final String replacedBy) {
        deprecates(successor, member, since, replacedBy);
    }

    @Given("the compiled semantic model removes {string}")
    public void removes(final String member) {
        this.attributes.removeIf(attribute -> attribute.name().equals(member));
    }

    /** Records the migration as a deployment does after Flyway applied it: with Flyway's own checksum. */
    @Given("a deployment applied {string} as it is")
    public void applied(final String migration) throws IOException {
        final String script = Files.readString(resources().resolve(MIGRATIONS + migration), StandardCharsets.UTF_8);
        this.applied = script;
        final int checksum = ChecksumCalculator.calculate(new StringResource(script));
        Files.writeString(resources().resolve(RELEASES + "applied-1.json"), """
                {
                  "migrations" : {
                    "%s" : %d
                  }
                }
                """.formatted(migration, checksum));
    }

    @Given("the record of the migrations a deployment applied is damaged")
    public void damagedRecord() throws IOException {
        Files.writeString(resources().resolve(RELEASES + "applied-1.json"), "{ \"migrations\" : [ ");
    }

    @Given("somebody edited line {int} of the released migration {string}")
    public void edited(final int line, final String migration) throws IOException {
        final Path file = resources().resolve(MIGRATIONS + migration);
        final List<String> lines = new ArrayList<>(Files.readAllLines(file));
        lines.set(line - 1, lines.get(line - 1) + " -- edited");
        Files.write(file, lines);
    }

    // [at -> scn~translation.migration-generator-count-the-stored-rows-as-saved-once-when-the-version-is-added~1]
    // [at -> scn~translation.migration-generator-adds-a-value-to-an-enumeration~1]
    // [at -> scn~translation.migration-generator-refuses-removing-a-value-that-was-not-deprecated~1]
    // [at -> scn~translation.migration-generator-removes-a-deprecated-value~1]
    // [at -> scn~translation.migration-generator-write-only-the-difference-as-the-next-migration~1]
    // [at -> scn~translation.migration-generator-deprecate-an-element-before-removing-it~1]
    // [at -> scn~translation.migration-generator-remove-a-deprecated-element-in-a-breaking-version~1]
    // [at -> scn~translation.migration-generator-refuse-removing-an-element-that-was-not-deprecated~1]
    // [at -> scn~translation.migration-generator-refuse-a-required-attribute-the-stored-rows-lack~1]
    // [at -> scn~translation.migration-generator-refuse-replacing-an-attribute-of-an-append-only-aggregate-with-copied-values~1]
    // [at -> scn~translation.migration-generator-refuse-a-released-migration-that-changed~1]
    // [at -> scn~translation.migration-generator-fail-the-build-while-the-deployed-version-still-uses-a-deprecated-element~1]
    // [at -> scn~translation.migration-generator-remove-an-element-once-no-release-uses-it~1]
    // [at -> scn~translation.migration-generator-refuse-to-rewrite-a-migration-a-deployment-applied~1]
    // [at -> scn~translation.migration-generator-rewrite-a-migration-no-deployment-applied~1]
    // [at -> scn~translation.migration-generator-write-the-change-as-the-next-release-after-a-deployment~1]
    // [at -> scn~translation.migration-generator-refuse-a-damaged-record-of-applied-migrations~1]
    @When("the build releases the compiled semantic model as release {string}")
    public void release(final String release) {
        this.refused = catchThrowableOfType(ModelReleaseException.class, () -> this.outcome = releases(release)
                .release(model()));
    }

    @Then("the migration {string} is written")
    public void written(final String migration) {
        assertThat(this.refused).isNull();
        assertThat(this.outcome.migration()).contains(resources().resolve(MIGRATIONS + migration));
        assertThat(classes().resolve(MIGRATIONS + migration)).exists();
    }

    @Then("it adds the column {string} to the table {string} and nothing else")
    public void addsTheColumn(final String column, final String table) throws IOException {
        assertThat(statements()).containsExactly("ALTER TABLE \"" + table + "\" ADD COLUMN IF NOT EXISTS \"" + column
                + "\" TEXT");
    }

    // [utest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Then("it adds the column {string} to the table {string} with every stored row at version 1")
    public void addsTheVersionColumn(final String column, final String table) throws IOException {
        assertThat(statements()).containsExactly("ALTER TABLE \"" + table + "\" ADD COLUMN IF NOT EXISTS \"" + column
                + "\" BIGINT NOT NULL DEFAULT 1");
    }

    @Then("the change is classified compatible as version {string}")
    public void compatible(final String version) {
        assertThat(this.outcome.kind()).isEqualTo(ChangeKind.COMPATIBLE);
        assertThat(this.outcome.version()).hasValueSatisfying(next -> assertThat(next).hasToString(version));
    }

    @Then("the change is classified breaking as version {string}")
    public void breaking(final String version) {
        assertThat(this.outcome.kind()).isEqualTo(ChangeKind.BREAKING);
        assertThat(this.outcome.version()).hasValueSatisfying(next -> assertThat(next).hasToString(version));
    }

    @Then("the migration {string} adds the column {string}, keeps the column {string}, and copies its values")
    public void addsKeepsAndCopies(final String migration, final String added, final String kept) throws IOException {
        written(migration);
        assertThat(statements()).containsExactly(
                "ALTER TABLE \"customer\" ADD COLUMN IF NOT EXISTS \"" + added + "\" TEXT",
                "UPDATE \"customer\" SET \"" + added + "\" = \"" + kept + "\" WHERE \"" + added + "\" IS NULL");
    }

    @Then("the migration {string} replaces the check {string} with one that allows {string}, {string}, and {string}")
    public void replacesTheCheck(final String migration, final String check, final String first, final String second,
            final String third) throws IOException {
        replacesTheCheck(migration, check, List.of(first, second, third));
    }

    @Then("the migration {string} replaces the check {string} with one that allows {string} and {string}")
    public void replacesTheCheck(final String migration, final String check, final String first, final String second)
            throws IOException {
        replacesTheCheck(migration, check, List.of(first, second));
    }

    private void replacesTheCheck(final String migration, final String check, final List<String> values)
            throws IOException {
        written(migration);
        assertThat(statements()).containsExactly(
                "ALTER TABLE \"customer\" DROP CONSTRAINT IF EXISTS \"" + check + "\"",
                "ALTER TABLE \"customer\" ADD CONSTRAINT \"" + check + "\" CHECK (\"tier\" IN ("
                        + String.join(", ", values.stream().map(value -> "'" + value + "'").toList()) + "))");
    }

    @Then("the build fails with {string} naming {string} and asking to deprecate {string} first")
    public void failsAskingToDeprecateTheValue(final String code, final String member, final String value) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(member,
                "deprecate " + value + " first", "@Attribute(deprecatedValues = ...)");
    }

    @Then("the migration {string} drops the column {string}")
    public void drops(final String migration, final String column) throws IOException {
        written(migration);
        assertThat(statements()).containsExactly("ALTER TABLE \"customer\" DROP COLUMN IF EXISTS \"" + column + "\"");
    }

    @Then("the ontology marks {string} owl:deprecated")
    public void deprecatedInTheOntology(final String member) {
        assertThat(TurtleWriter.write(model())).contains("ex:" + member + " a owl:DatatypeProperty ;")
                .contains("owl:deprecated true", "sg:replacedBy ex:Customer.fullName");
    }

    @Then("a client that still uses {string} compiles with a deprecation warning")
    public void clientWarned(final String member) throws IOException {
        final Path sources = Files.createDirectories(this.project.resolve("client/com/example"));
        Files.writeString(sources.resolve("CustomerBase.java"), """
                package com.example;

                public abstract class CustomerBase {
                    @Deprecated(since = "2", forRemoval = true)
                    @net.skycomposer.semanticgraph.annotation.Attribute(replacedBy = "fullName")
                    protected String %s;
                }
                """.formatted(member));
        Files.writeString(sources.resolve("Report.java"), """
                package com.example;

                public class Report {
                    public String owner(final CustomerBase customer) {
                        return customer.%s;
                    }
                }
                """.formatted(member));
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            final boolean compiled = compiler.getTask(new StringWriter(), files, diagnostics, List.of("-proc:none",
                    "-classpath", System.getProperty("java.class.path"), "-d", Files.createDirectories(this.project
                            .resolve("client-classes")).toString()), null, files.getJavaFileObjects(
                                    sources.resolve("CustomerBase.java"), sources.resolve("Report.java"))).call();
            assertThat(compiled).isTrue();
        }
        assertThat(diagnostics.getDiagnostics()).anySatisfy(diagnostic -> {
            assertThat(diagnostic.getKind()).isEqualTo(Diagnostic.Kind.MANDATORY_WARNING);
            assertThat(diagnostic.getMessage(Locale.ROOT)).contains(member, "marked for removal");
            assertThat(diagnostic.getSource().getName()).endsWith("Report.java");
        });
    }

    @Then("the build fails with {string} naming {string} and asking to deprecate it first")
    public void failsAskingToDeprecate(final String code, final String member) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(member,
                "@Deprecated(since = ..., forRemoval = true)");
    }

    @Then("the build fails with {string} naming {string} and asking to add it as optional")
    public void failsAskingForOptional(final String code, final String member) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(member,
                "Add it as optional");
    }

    @Then("the build fails with {string} naming {string} and asking to keep the stored rows as they are")
    public void failsAskingToKeepTheRows(final String code, final String member) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(member,
                "Keep the stored rows as they are");
    }

    @Then("the build fails with {string} naming {string} at {string}")
    public void fails(final String code, final String file, final String where) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(file, where);
    }

    @Then("the build fails with {string} naming {string} and asking for the next release or a reset of the deployment")
    public void failsAskingForTheNextRelease(final String code, final String migration) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(migration,
                "semanticGraph.release", "reset the database");
    }

    @Then("the build fails with {string} naming {string} and asking to restore it")
    public void failsAskingToRestore(final String code, final String record) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(record,
                "Restore");
    }

    @Then("the migration {string} is unchanged")
    public void unchanged(final String migration) throws IOException {
        assertThat(Files.readString(resources().resolve(MIGRATIONS + migration), StandardCharsets.UTF_8))
                .isEqualTo(this.applied);
    }

    @Then("it creates the column {string}")
    public void createsTheColumn(final String column) throws IOException {
        assertThat(Files.readString(this.outcome.migration().orElseThrow(), StandardCharsets.UTF_8)).contains("\""
                + column + "\" TEXT");
    }

    @Then("the build fails with {string} naming {string}, release {string}, and {string}")
    public void failsNamingTheUse(final String code, final String member, final String release, final String use) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(member,
                "release " + release + " still used", use + ":");
    }

    @Then("no migration is written for release {string}")
    public void noMigrationForTheRelease(final String release) throws IOException {
        try (Stream<Path> files = Files.list(resources().resolve(MIGRATIONS))) {
            assertThat(files.map(file -> file.getFileName().toString())).containsExactly(
                    "V1__semantic_graph_1_0.sql");
        }
        assertThat(resources().resolve("META-INF/semantic-graph/releases/uses-" + release + ".json")).doesNotExist();
    }

    @Then("no migration is written")
    public void noMigration() throws IOException {
        try (Stream<Path> files = Files.list(resources().resolve(MIGRATIONS))) {
            assertThat(files.map(file -> file.getFileName().toString())).containsExactly(
                    "V1__semantic_graph_1_0.sql");
        }
    }

    private Map<String, List<String>> uses() {
        return DeprecatedUses.scan(model(), classes(), classes().resolve("semanticgraph/queries"));
    }

    private void compile(final Map<String, String> sources) throws IOException {
        final Path folder = Files.createDirectories(this.project.resolve("src/main/java/com/example"));
        final List<Path> files = new ArrayList<>();
        for (final Map.Entry<String, String> source : sources.entrySet()) {
            files.add(Files.writeString(folder.resolve(source.getKey() + ".java"), source.getValue()));
        }
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            assertThat(compiler.getTask(new StringWriter(), manager, diagnostics, List.of("-proc:none", "-d",
                    Files.createDirectories(classes()).toString()), null, manager.getJavaFileObjectsFromPaths(files))
                    .call()).as(diagnostics.getDiagnostics().toString()).isTrue();
        }
    }

    private ModelReleases releases(final String release) {
        return new ModelReleases(resources(), classes(), release);
    }

    private Path resources() {
        return this.project.resolve("src/main/resources");
    }

    private Path classes() {
        return this.project.resolve("target/classes");
    }

    private List<String> statements() throws IOException {
        final String script = Files.readString(this.outcome.migration().orElseThrow()).replaceAll("(?m)^--.*$", "");
        return Stream.of(script.split(";\n")).map(String::strip).filter(statement -> !statement.isEmpty()).toList();
    }

    private SemanticModel model() {
        return new SemanticModel("urn:example#", "ex", List.of(new Concept(this.concept, "com.example." + this.concept,
                ConceptKind.AGGREGATE, "", "", List.of(), IDENTITY, this.attributes, List.of(), List.of(), false, this.version,
                this.appendOnly)), List.of());
    }
}
