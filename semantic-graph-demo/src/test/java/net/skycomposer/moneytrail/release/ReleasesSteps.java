package net.skycomposer.moneytrail.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.maven.DeprecatedUses;
import net.skycomposer.semanticgraph.maven.ModelReleaseException;
import net.skycomposer.semanticgraph.maven.ModelReleases;
import net.skycomposer.semanticgraph.maven.SqlArtifacts;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;

/** The build's steps of Money Trail's releases: its released files, copied, released again as a later release. */
public class ReleasesSteps {
    private static final Path CLASSES = Path.of("target/classes");
    private static final SemanticModel MODEL = SemanticModels.load(ReleasesSteps.class.getClassLoader());

    private Path copy;
    private ModelReleaseException refused;
    private Path queries;
    private List<String> problems;

    @Before
    public void copyTheReleasedFiles() throws IOException {
        this.copy = Files.createTempDirectory("money-trail");
        final Path releases = Path.of("src/main/resources");
        try (Stream<Path> files = Files.walk(releases)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                final Path target = this.copy.resolve("resources").resolve(releases.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }

    @After
    public void deleteTheCopy() throws IOException {
        try (Stream<Path> files = Files.walk(this.copy)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    @Given("release 2 still reads the owner name in {string}")
    public void releaseTwoStillReads(final String method) {
        final Map<String, List<String>> uses = DeprecatedUses.scan(MODEL, CLASSES, CLASSES.resolve(
                "semanticgraph/queries"));
        assertThat(uses).containsKey("Account.ownerName");
        assertThat(uses.get("Account.ownerName")).anySatisfy(use -> assertThat(use).startsWith(method + ":"));
        assertThat(this.copy.resolve("resources/META-INF/semantic-graph/releases/uses-2.json")).content()
                .contains(method);
    }

    // [at -> scn~add-a-beneficial-owner.refuses-an-early-removal~1]
    @When("release 3 removes the owner name")
    public void releaseThreeRemovesIt() {
        final SemanticModel withoutOwnerName = new SemanticModel(MODEL.namespace(), MODEL.prefix(),
                MODEL.concepts().stream().map(ReleasesSteps::withoutOwnerName).toList(), MODEL.events());
        this.refused = catchThrowableOfType(ModelReleaseException.class, () -> new ModelReleases(
                this.copy.resolve("resources"), this.copy.resolve("classes"), "3").release(withoutOwnerName));
    }

    @Then("the build fails with {string} naming {string} and {string}")
    public void fails(final String code, final String member, final String use) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.problems()).singleElement().asString().startsWith(code + ":").contains(member,
                "release 2", use + ":");
    }

    @Given("the report {string} names the column {string} of a customer")
    public void theReportNamesTheColumn(final String report, final String column) throws IOException {
        this.queries = this.copy.resolve("resources/semanticgraph/queries");
        // The bank's own reports pass the check before one of them is changed.
        assertThat(SqlArtifacts.checkNativeQueries(MODEL, this.queries)).isEmpty();
        final Path query = this.queries.resolve(report + ".sql");
        final String sql = Files.readString(query);
        assertThat(sql).contains("c.full_name");
        Files.writeString(query, sql.replaceFirst("c\\.full_name", "c." + column));
    }

    // [at -> scn~report-the-banks-money-flows.refuses-a-report-with-an-unknown-column~1]
    @When("the build checks the bank's reports")
    public void theBuildChecksTheReports() {
        this.problems = SqlArtifacts.checkNativeQueries(MODEL, this.queries);
    }

    @Then("the build refuses the report with {string} naming {string} and {string}")
    public void refusesTheReport(final String code, final String report, final String column) {
        assertThat(this.problems).singleElement().asString().startsWith(code + ":").contains(report, column);
    }

    private static Concept withoutOwnerName(final Concept concept) {
        return new Concept(concept.name(), concept.javaType(), concept.kind(), concept.label(), concept.definition(),
                concept.broader(), concept.identity(), concept.attributes().stream()
                        .filter(attribute -> !attribute.name().equals("ownerName")).toList(), concept.relations(),
                concept.rules(), concept.asynchronousWrites());
    }
}
