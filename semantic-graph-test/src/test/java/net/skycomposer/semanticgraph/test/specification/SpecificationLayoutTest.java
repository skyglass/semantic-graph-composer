package net.skycomposer.semanticgraph.test.specification;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpecificationLayoutTest {
    private static final Path ROOT = Path.of("..");

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    // [utest -> dsn~scenarios-proven-by-cucumber~1]
    @Test
    void theLibrarysSpecificationIsFiledByFeatureRequirementAndUseCase() {
        assertThat(SpecificationLayout.of(ROOT.resolve("doc")).problems()).isEmpty();
    }

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    @Test
    void refusesARequirementThatNoIndexNames(@TempDir final Path doc) throws IOException {
        Files.writeString(doc.resolve("system_requirements.md"), "# Index\n");
        final Path requirement = Files.createDirectories(doc.resolve("design/domain/shop/requirements/place-an-order"));
        Files.writeString(doc.resolve("design/domain/shop/feature.md"), "# Shop\n[gone](requirements/gone.md)\n");
        Files.writeString(requirement.resolve("requirement.md"), "# Place an Order\n");
        Files.createDirectories(requirement.resolve("order-placer"));

        assertThat(SpecificationLayout.of(doc).problems()).extracting(problem -> problem.substring(0, 13))
                .containsExactlyInAnyOrder("E-SGR-SPEC-9:", "E-SGR-SPEC-8:", "E-SGR-SPEC-9:", "E-SGR-SPEC-9:");
    }

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    // [utest -> dsn~scenarios-proven-by-cucumber~1]
    @Test
    void refusesAFeatureThatDoesNotParseAndAScenarioThatRunsWithoutATest(@TempDir final Path doc) throws IOException {
        Files.writeString(doc.resolve("system_requirements.md"), "# Index\n");
        Files.writeString(doc.resolve("broken.feature"), "Feature: broken\n  Scenario: one\n    Given a step\n  Nonsense\n");
        Files.writeString(doc.resolve("runs.feature"), "@pending\nFeature: later\n  Scenario: waits\n    Given a step\n"
                + "\nFeature: never\n");
        Files.writeString(doc.resolve("now.feature"), "Feature: now\n  # Needs: at\n  Scenario: tested\n    Given a step\n\n"
                + "  Scenario: untested\n    Given a step\n\n  @pending\n  Scenario: later\n    Given a step\n");

        final List<String> problems = SpecificationLayout.of(doc).problems();

        assertThat(problems).anySatisfy(problem -> assertThat(problem).startsWith("E-SGR-SPEC-1:").contains("broken.feature"));
        assertThat(problems).anySatisfy(problem -> assertThat(problem).startsWith("E-SGR-SPEC-10:").contains("'untested'"));
        assertThat(problems).noneSatisfy(problem -> assertThat(problem).contains("'tested'", "'later'", "'waits'"));
    }

    // [utest -> dsn~scenarios-proven-by-cucumber~1]
    @Test
    void everyCucumberSuiteExcludesPendingScenarios() throws IOException {
        final Pattern cucumber = Pattern.compile("@IncludeEngines\\(\"cucumber\"\\)");
        final List<Path> suites;
        try (Stream<Path> files = Files.walk(ROOT)) {
            suites = files.filter(file -> file.toString().endsWith(".java") && !file.toString().contains("/target/"))
                    .filter(file -> cucumber.matcher(read(file)).find()).toList();
        }
        assertThat(suites).hasSizeGreaterThanOrEqualTo(5).allSatisfy(suite -> assertThat(read(suite))
                .as(suite.toString()).containsPattern("@ExcludeTags\\((\\{[^}]*)?\"pending\""));
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
