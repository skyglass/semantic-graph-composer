package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.SemanticModel;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The steps of {@code semantic-model-generator}: a domain model written to a temporary project, then generated. */
public class SemanticModelGeneratorSteps {
    private Path project;
    private String row;
    private ModelGenerator.Generated generated;
    private String client;
    private Map<String, String> committed;

    @Before
    public void createTheProject() throws IOException {
        this.project = Files.createTempDirectory("project");
    }

    @After
    public void deleteTheProject() throws IOException {
        try (var files = Files.walk(this.project)) {
            for (final Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    @Given("the domain model of the context {string} lists the aggregate {string} with identity {string} and attribute {string} of type {string}")
    public void aggregate(final String context, final String concept, final String identity, final String attribute,
            final String datatype) {
        this.row = "| " + concept + " | aggregate | `" + identity + "`: TEXT | `" + attribute + "`: " + datatype
                + " | none | none | none |";
    }

    @Given("the domain model of the context {string} lists the aggregate {string} with identity {string} and attribute {string} written {string}")
    public void aggregateWritten(final String context, final String concept, final String identity,
            final String attribute, final String cell) {
        this.row = "| " + concept + " | aggregate | `" + identity + "`: TEXT | " + cell + " | none | none | none |";
    }

    @Given("the domain model of the context {string} lists the aggregate {string} of the kind {string} with identity {string}")
    public void aggregateOfAKind(final String context, final String concept, final String kind, final String identity) {
        this.row = "| " + concept + " | " + kind + " | `" + identity + "`: TEXT | none | none | none | none |";
    }

    @Given("the domain model of the context {string} lists the aggregate {string} without identity")
    public void aggregateWithoutIdentity(final String context, final String concept) {
        this.row = "| " + concept + " | aggregate | none | none | none | none | none |";
    }

    @Given("the domain model of the context {string} lists the aggregate {string} with the relationship {string} to {string}")
    public void aggregateWithARelationship(final String context, final String concept, final String relationship,
            final String target) {
        this.row = "| " + concept + " | aggregate | `customerId`: TEXT | none | `" + relationship + "` many " + target
                + " | none | none |";
    }

    // [at -> scn~semantic-model.semantic-model-generator-generates-annotated-base-classes-from-the-concept-tables~1]
    // [at -> scn~semantic-model.semantic-model-generator-refuses-a-concept-table-row-without-identity~1]
    // [at -> scn~semantic-model.semantic-model-generator-refuses-a-relationship-to-an-unknown-concept~1]
    // [at -> scn~semantic-model.semantic-model-generator-generates-an-append-only-aggregate~1]
    @When("the developer builds the application")
    // [at -> scn~semantic-model.semantic-model-generator-generates-the-same-files-again~1]
    public void build() throws IOException {
        if (this.client != null) {
            this.generated = ModelGenerator.generate(this.project, List.of(Path.of("doc/model.md")),
                    "com.example.moneytrail");
            releases("2").release(moneyTrail(true));
            return;
        }
        final Path model = Files.createDirectories(this.project.resolve("doc")).resolve("model.md");
        Files.writeString(model, "# Sales\n\n## Concepts\n\n| Concept | Kind | Identity | Attributes | Relationships"
                + " | Broader | Definition |\n|---|---|---|---|---|---|---|\n" + this.row + "\n");
        this.generated = ModelGenerator.generate(this.project, List.of(Path.of("doc/model.md")), "com.example.sales");
    }

    @Then("the class {string} is generated with {string}, {string} on {string}, and {string} on {string}")
    public void generated(final String type, final String kind, final String identity, final String identityField,
            final String attribute, final String attributeField) {
        assertThat(this.generated.problems()).isEmpty();
        assertThat(this.generated.sources().get("com/example/sales/" + type + ".java")).contains(kind + "(",
                "public abstract class " + type, identity + "\n    protected String " + identityField + ";",
                attribute + "\n    protected String " + attributeField + ";");
    }

    @Then("the class {string} is generated with {string} on {string}, with {string}, and without {string}")
    public void generatedAppendOnly(final String type, final String argument, final String kind, final String with,
            final String without) {
        assertThat(this.generated.problems()).isEmpty();
        assertThat(this.generated.sources().get("com/example/sales/" + type + ".java")).contains(kind + "(value = ",
                argument + ")", with).doesNotContain(without);
    }

    // [at -> scn~semantic-model.semantic-model-generator-generates-an-enumeration~1]
    @Then("the class {string} is generated with {string} on {string}")
    public void generatedOn(final String type, final String annotation, final String field) {
        assertThat(this.generated.problems()).isEmpty();
        assertThat(this.generated.sources().get("com/example/sales/" + type + ".java")).contains(annotation
                + "\n    protected String " + field + ";");
    }

    @Then("the developer's class {string} is not generated")
    public void notGenerated(final String type) {
        assertThat(this.generated.sources()).doesNotContainKey("com/example/sales/" + type + ".java");
    }

    @Then("the build fails with {string} naming the row of {string} in the domain model")
    public void failsNamingTheRow(final String code, final String concept) {
        assertThat(this.generated.sources()).isEmpty();
        assertThat(this.generated.problems()).singleElement().asString().startsWith(code)
                .contains("doc/model.md:7", "the row of " + concept);
    }

    @Then("the build fails with {string} naming {string} in the domain model")
    public void failsNaming(final String code, final String named) {
        assertThat(this.generated.sources()).isEmpty();
        assertThat(this.generated.problems()).singleElement().asString().startsWith(code)
                .contains("doc/model.md:7", named);
    }

    @Given("the client {string} committed its domain model and its released models of versions {string} and {string}")
    public void committed(final String client, final String first, final String second) throws IOException {
        this.client = client;
        Files.writeString(Files.createDirectories(this.project.resolve("doc")).resolve("model.md"), "# " + client
                + "\n\n## Concepts\n\n| Concept | Kind | Identity | Attributes | Relationships | Broader | Definition |\n"
                + "|---|---|---|---|---|---|---|\n| Account | aggregate | `accountNumber`: TEXT | `kind`: TEXT; `version`:"
                + " BIGINT, aggregate version | none | none | An account. |\n");
        assertThat(releases("1").release(moneyTrail(false)).version()).hasValueSatisfying(
                version -> assertThat(version).hasToString(first));
        assertThat(releases("2").release(moneyTrail(true)).version()).hasValueSatisfying(
                version -> assertThat(version).hasToString(second));
        this.generated = ModelGenerator.generate(this.project, List.of(Path.of("doc/model.md")),
                "com.example.moneytrail");
        this.committed = files();
    }

    @Given("its generated base classes and migrations {string} and {string} were deleted")
    public void deleted(final String first, final String second) throws IOException {
        this.generated = null;
        try (Stream<Path> migrations = Files.walk(this.project.resolve("target"))) {
            for (final Path file : migrations.filter(path -> path.getFileName().toString().startsWith(first + "__")
                    || path.getFileName().toString().startsWith(second + "__")).toList()) {
                Files.delete(file);
            }
        }
        try (Stream<Path> migrations = Files.walk(this.project.resolve("src"))) {
            for (final Path file : migrations.filter(path -> path.getFileName().toString().matches("V[12]__.*"))
                    .toList()) {
                Files.delete(file);
            }
        }
    }

    @Then("the base classes and the migrations are generated byte for byte as before")
    public void sameAsBefore() throws IOException {
        assertThat(files()).isEqualTo(this.committed);
    }

    private ModelReleases releases(final String release) {
        return new ModelReleases(this.project.resolve("src/main/resources"), this.project.resolve("target/classes"),
                release);
    }

    /** The files the build wrote: the generated sources, the released models, and the migrations. */
    private Map<String, String> files() throws IOException {
        final Map<String, String> files = new TreeMap<>();
        this.generated.sources().forEach((name, source) -> files.put("sources/" + name, source));
        try (Stream<Path> written = Files.walk(this.project.resolve("src/main/resources"))) {
            for (final Path file : written.filter(Files::isRegularFile).toList()) {
                files.put(this.project.relativize(file).toString(), Files.readString(file));
            }
        }
        return files;
    }

    private static SemanticModel moneyTrail(final boolean withBalance) {
        final List<Attribute> attributes = withBalance
                ? List.of(new Attribute("kind", Datatype.TEXT, false), new Attribute("balance", Datatype.DECIMAL, false),
                        new Attribute("version", Datatype.BIGINT, true))
                : List.of(new Attribute("kind", Datatype.TEXT, false), new Attribute("version", Datatype.BIGINT, true));
        final Concept account = new Concept("Account", "com.example.moneytrail.Account", ConceptKind.AGGREGATE, "", "",
                List.of(), new Attribute("accountNumber", Datatype.TEXT, true), attributes, List.of(), List.of(), true,
                "version");
        return new SemanticModel("urn:moneytrail#", "moneytrail", List.of(account), List.of(new EventType(
                "AccountClosed", "com.example.moneytrail.AccountClosed", "Account", 1, List.of(new Attribute("closedAt",
                        Datatype.TIMESTAMP, false)))));
    }
}
