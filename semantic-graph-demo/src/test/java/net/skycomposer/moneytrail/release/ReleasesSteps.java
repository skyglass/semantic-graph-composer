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
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;

/** The build's steps of Money Trail's releases: its released files, copied, released again as a later release. */
public class ReleasesSteps {
    private static final Path CLASSES = Path.of("target/classes");
    private static final SemanticModel MODEL = SemanticModels.load(ReleasesSteps.class.getClassLoader());

    private Path copy;
    private ModelReleaseException refused;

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

    private static Concept withoutOwnerName(final Concept concept) {
        return new Concept(concept.name(), concept.javaType(), concept.kind(), concept.label(), concept.definition(),
                concept.broader(), concept.identity(), concept.attributes().stream()
                        .filter(attribute -> !attribute.name().equals("ownerName")).toList(), concept.relations(),
                concept.rules(), concept.asynchronousWrites());
    }
}
