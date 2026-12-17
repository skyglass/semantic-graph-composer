package net.skycomposer.semanticgraph.maven.sql;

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
import net.skycomposer.semanticgraph.maven.SqlArtifacts;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;

/** The build's steps of {@code relational-schema-migrator}: native queries in a temporary project, checked. */
public class NativeQueriesSteps {
    private final List<Concept> concepts = new ArrayList<>();
    private Path queries;
    private List<String> problems;

    @Before
    public void createTheQueryFolder() throws IOException {
        this.queries = Files.createTempDirectory("queries");
    }

    @After
    public void deleteTheQueryFolder() throws IOException {
        try (var files = Files.walk(this.queries)) {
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

    @Given("the native query {string} is {string}")
    public void aNativeQuery(final String name, final String sql) throws IOException {
        Files.writeString(this.queries.resolve(name + ".sql"), sql);
    }

    // [at -> scn~persistence.relational-schema-migrator-refuses-a-native-query-with-a-column-the-model-lacks~1]
    // [at -> scn~persistence.relational-schema-migrator-refuses-a-value-written-into-a-native-query~1]
    @When("the build checks the native queries")
    public void check() {
        this.problems = SqlArtifacts.checkNativeQueries(new SemanticModel("urn:example#", "ex", this.concepts,
                List.of()), this.queries);
    }

    @Then("the build fails with {string} naming {string} and {string}")
    public void fails(final String code, final String query, final String named) {
        assertThat(this.problems).singleElement().asString().startsWith(code + ":").contains(query, named);
    }
}
