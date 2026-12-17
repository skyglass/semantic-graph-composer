package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
    @When("the developer builds the application")
    public void build() throws IOException {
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
}
