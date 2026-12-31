package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.NextStep;

/**
 * Every error code the library raises while the application runs carries one next step, and no build error carries
 * one ({@code tell-a-caller-whether-to-retry-find-again-or-stop}): a new run-time code without a next step fails here.
 */
class NextStepArchitectureTest {
    private static final Pattern CODE = Pattern.compile("[\"'](E-SGR-([A-Z]{2,5})-([1-9][0-9]*))[\":]");
    /** The modules of codes raised while the application runs; WSP: the workspace studio's provisioner (GH-73). */
    private static final Set<String> RUN_TIME = Set.of("SPR", "HIB", "TRN", "WSP");
    /** The codes of the database's triggers, raised while the application runs. */
    private static final Set<String> TRIGGERS = Set.of("E-SGR-SQL-6", "E-SGR-SQL-7", "E-SGR-SQL-9");
    /** The codes of the choice of the database's plugin, raised at the build and at the application's start too. */
    private static final Set<String> PLUGIN_CHOICE = Set.of("E-SGR-SQL-10", "E-SGR-SQL-11", "E-SGR-SQL-12",
            // A path the plugin does not follow, refused when the application asks it (ADR-57).
            "E-SGR-SQL-13");

    // [utest -> dsn~errors-with-codes-and-mitigations~1]
    @Test
    void everyRunTimeCodeHasOneNextStepAndNoBuildCodeHasOne() throws IOException {
        final Set<String> runTime = new TreeSet<>();
        final Set<String> build = new TreeSet<>();
        final Path root = Path.of("..").toAbsolutePath().normalize();
        try (Stream<Path> modules = Files.list(root)) {
            for (final Path file : modules.filter(module -> module.getFileName().toString().startsWith(
                    "semantic-graph-")).map(module -> module.resolve("src/main/java")).filter(Files::isDirectory)
                    .flatMap(NextStepArchitectureTest::javaFiles).toList()) {
                final Matcher matcher = CODE.matcher(Files.readString(file));
                while (matcher.find()) {
                    final String code = matcher.group(1);
                    (RUN_TIME.contains(matcher.group(2)) || TRIGGERS.contains(code) || PLUGIN_CHOICE.contains(code)
                            ? runTime : build).add(code);
                }
            }
        }
        assertThat(runTime).as("the run-time codes of the production sources").hasSizeGreaterThan(30);
        assertThat(runTime.stream().filter(code -> NextStep.of(code).isEmpty()))
                .as("run-time codes without a next step").isEmpty();
        assertThat(build).as("the build codes of the production sources").isNotEmpty();
        assertThat(build.stream().filter(code -> NextStep.of(code).isPresent()))
                .as("build codes with a next step").isEmpty();
    }

    private static Stream<Path> javaFiles(final Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList().stream();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
