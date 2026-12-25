package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;

/** The steps of {@code semantic-trace-checker}: a domain model in a temporary project, and the compiled model. */
public class SemanticTraceCheckerSteps {
    private Path project;
    private final List<String> rows = new ArrayList<>();
    private final List<String> mapping = new ArrayList<>();
    private final List<Concept> compiled = new ArrayList<>();
    private List<String> problems;

    @Before
    public void createTheProject() throws IOException {
        this.project = Files.createTempDirectory("traced");
    }

    @After
    public void deleteTheProject() throws IOException {
        try (var files = Files.walk(this.project)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    @Given("the domain model lists the aggregate {string}")
    public void anAggregate(final String concept) {
        anAggregateWithIdentity(concept, "id");
    }

    @Given("the domain model lists the aggregate {string} with identity {string}")
    public void anAggregateWithIdentity(final String concept, final String identity) {
        this.rows.add("| " + concept + " | aggregate | `" + identity + "`: TEXT | none | none | none | none |");
    }

    @Given("no class is annotated as the aggregate {string}")
    public void noClass(final String concept) {
        assertThat(this.compiled).noneMatch(compiledConcept -> compiledConcept.name().equals(concept));
    }

    @Given("the class {string} is annotated as the aggregate {string} with identity {string}")
    public void anAnnotatedClass(final String type, final String concept, final String identity) {
        this.compiled.add(concept(type, concept, identity, List.of()));
    }

    @Given("the class {string} is annotated as the aggregate {string} with identity {string} and the attribute {string}")
    public void anAnnotatedClassWithAnAttribute(final String type, final String concept, final String identity,
            final String attribute) {
        this.compiled.add(concept(type, concept, identity, List.of(text(attribute))));
    }

    @Given("the Code Mapping of the domain model lists {string} as {string} by {string} in the module {string}")
    public void aCodeMappingRow(final String element, final String status, final String type, final String module) {
        this.mapping.add("| " + element + " | `" + type + "` | `" + module + "` | " + status + " |");
    }

    @Given("the module {string} has no class {string}")
    public void aModuleWithoutTheClass(final String module, final String type) throws IOException {
        Files.createDirectories(this.project.resolve(module).resolve("src/main/java"));
        assertThat(this.project.resolve(module).resolve("src/main/java/" + type + ".java")).doesNotExist();
    }

    // [at -> scn~specification.semantic-trace-checker-passes-when-the-domain-model-and-the-code-agree~1]
    // [at -> scn~specification.semantic-trace-checker-fails-on-a-concept-missing-in-the-code~1]
    // [at -> scn~specification.semantic-trace-checker-fails-on-an-annotated-member-the-domain-model-lacks~1]
    // [at -> scn~specification.semantic-trace-checker-fails-on-an-implemented-code-mapping-row-whose-type-is-missing~1]
    @When("the build checks the trace")
    public void check() throws IOException {
        final StringBuilder text = new StringBuilder("# Billing\n\nOntology: `https://billing.example/ontology#`, prefix `bill`\n\n");
        if (!this.rows.isEmpty()) {
            text.append("## Concepts\n\n| Concept | Kind | Identity | Attributes | Relationships | Broader | Definition |\n"
                    + "|---|---|---|---|---|---|---|\n").append(String.join("\n", this.rows)).append("\n\n");
        }
        if (!this.mapping.isEmpty()) {
            text.append("## Code Mapping\n\n| Domain element | Java | Module | Status |\n|---|---|---|---|\n")
                    .append(String.join("\n", this.mapping)).append('\n');
        }
        final Path model = this.project.resolve("model.md");
        Files.writeString(model, text);
        final List<String> unreadable = new ArrayList<>();
        final DomainModel read = DomainModelReader.read(model, Path.of("model.md"), unreadable);
        assertThat(unreadable).isEmpty();
        this.problems = new ArrayList<>(SemanticTrace.compare(List.of(read), new SemanticModel(
                "https://billing.example/ontology#", "bill", this.compiled, List.of())));
        this.problems.addAll(SemanticTrace.codeMapping(model, Path.of("model.md"), this.project));
    }

    @Then("it passes")
    public void itPasses() {
        assertThat(this.problems).isEmpty();
    }

    @Then("it fails with an error that names {string} and its row in the domain model")
    public void itFailsNamingTheRow(final String name) {
        assertThat(this.problems).anySatisfy(problem -> assertThat(problem).contains(name).containsPattern(
                "model\\.md:[0-9]+"));
    }

    @Then("it fails with an error that names {string} and the class {string}")
    public void itFailsNamingTheClass(final String name, final String type) {
        assertThat(this.problems).anySatisfy(problem -> assertThat(problem).contains("E-SGR-GEN-10").contains(name)
                .contains(type));
    }

    private static Concept concept(final String type, final String name, final String identity,
            final List<Attribute> attributes) {
        return new Concept(name, type, ConceptKind.AGGREGATE, name, "", List.of(), text(identity), attributes,
                List.of(), List.of(), false, "", false);
    }

    private static Attribute text(final String name) {
        return new Attribute(name, Datatype.TEXT, false, "", "", List.of(), List.of());
    }
}
