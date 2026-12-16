package net.skycomposer.semanticgraph.test.specification;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The steps of {@code scenario-deriver}: a specification written to a temporary folder, then checked. */
public class ScenarioDeriverSteps {
    private Path root;
    private final List<String> criteria = new ArrayList<>();
    private final List<String> questions = new ArrayList<>();
    private final List<String> concepts = new ArrayList<>();
    private final StringBuilder scenarios = new StringBuilder();
    private List<String> problems;

    @Before
    public void createTheFolder() throws IOException {
        this.root = Files.createTempDirectory("specification");
    }

    @After
    public void deleteTheFolder() throws IOException {
        try (var files = Files.walk(this.root)) {
            for (final Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    @Given("the backlog issue {string} has the acceptance criterion {string}")
    public void criterion(final String issue, final String criterion) {
        this.criteria.add(criterion);
    }

    @Given("the backlog issue {string} has the competency question {string}")
    public void question(final String issue, final String question) {
        this.questions.add(question);
    }

    @Given("the domain model has the concept {string} with the relationship {string}")
    public void concept(final String concept, final String relationship) {
        this.concepts.add("| " + concept + " | aggregate | none | none | `" + relationship + "` many " + concept + " |");
    }

    @Given("a scenario {string} names the criterion {string} and uses {string}")
    public void scenarioNamingACriterion(final String name, final String criterion, final String uses) {
        scenario(name, "# Criterion: " + criterion + "\n  # Uses: " + uses);
    }

    @Given("a scenario {string} uses {string}")
    public void scenarioUsing(final String name, final String uses) {
        scenario(name, "# Uses: " + uses);
    }

    @Given("no scenario names a criterion")
    public void noScenarioNamesACriterion() {
        scenario("Something else", "# Uses: Account");
        this.concepts.add("| Account | aggregate | none | none | none |");
    }

    @Given("no scenario names a question")
    public void noScenarioNamesAQuestion() {
        noScenarioNamesACriterion();
    }

    // [at -> scn~specification.scenario-deriver-accepts-scenarios-that-cover-every-criterion-in-the-words-of-the-model~1]
    // [at -> scn~specification.scenario-deriver-refuses-an-acceptance-criterion-without-a-scenario~1]
    // [at -> scn~specification.scenario-deriver-refuses-a-competency-question-without-a-scenario~1]
    // [at -> scn~specification.scenario-deriver-refuses-a-scenario-that-uses-an-unknown-concept~1]
    @When("the build checks the specification")
    public void check() throws IOException {
        final Path backlog = Files.createDirectories(this.root.resolve("backlog"));
        Files.writeString(backlog.resolve("004-follow-the-money.md"), "# Follow the Money\n\n"
                + "## Acceptance Criteria\n\n" + bullets(this.criteria) + "\n## Competency Questions\n\n"
                + bullets(this.questions));
        final Path model = this.root.resolve("model.md");
        Files.writeString(model, "# Model\n\n## Concepts\n\n| Concept | Kind | Identity | Attributes | Relationships |\n"
                + "|---|---|---|---|---|\n" + String.join("\n", this.concepts) + "\n");
        final Path specification = Files.createDirectories(this.root.resolve("specification/follow-the-money"));
        Files.writeString(specification.resolve("scenarios.feature"), "Feature: follow-the-money\n\n" + this.scenarios);
        this.problems = SpecificationCheck.of(backlog, this.root.resolve("specification"), model).problems();
    }

    @Then("the check passes")
    public void passes() {
        assertThat(this.problems).isEmpty();
    }

    @Then("the check fails with {string} naming {string}")
    public void fails(final String code, final String named) {
        assertThat(this.problems).singleElement().asString().startsWith(code).contains(named);
    }

    @Then("the check fails with {string} naming {string} and {string}")
    public void failsNaming(final String code, final String first, final String second) {
        assertThat(this.problems).singleElement().asString().startsWith(code).contains(first, second);
    }

    private void scenario(final String name, final String comments) {
        this.scenarios.append("  ").append(comments).append("\n  Scenario: ").append(name)
                .append("\n    Given a step\n\n");
    }

    private static String bullets(final List<String> items) {
        return items.stream().map(item -> "* " + item + "\n").reduce("", String::concat);
    }
}
