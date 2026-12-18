package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * No module but this test kit writes a code of the gateway ({@code E-SGC-<n>}, {@code W-SGC-<n>}) into a string of its
 * production code, so the library never raises a code of the gateway as its own (ADR-15). Comments may name the
 * gateway's codes they explain. One class, {@code GatewayAnswers}, holds the codes the library reads to translate the
 * gateway's answers into its own errors, and never builds an error message (maintainer, 2026-12-18, GH-38).
 */
class GatewayCodesArchitectureTest {
    private static final Pattern GATEWAY_CODE = Pattern.compile("\"[^\"\\n]*[EW]-SGC-[0-9]");
    private static final String READER = "GatewayAnswers.java";

    // [utest -> dsn~errors-with-codes-and-mitigations~1]
    @Test
    void noModuleButTheTestKitWritesACodeOfTheGatewayIntoAString() throws IOException {
        final Path root = Path.of("..").toAbsolutePath().normalize();
        try (Stream<Path> modules = Files.list(root)) {
            final List<Path> sources = modules.filter(module -> module.getFileName().toString().startsWith(
                    "semantic-graph-") && !module.getFileName().toString().equals("semantic-graph-test"))
                    .map(module -> module.resolve("src/main/java")).filter(Files::isDirectory).toList();
            assertThat(sources).as("the production sources of the modules").isNotEmpty();
            assertThat(sources.stream().flatMap(GatewayCodesArchitectureTest::javaFiles)
                    .filter(file -> !file.getFileName().toString().equals(READER))
                    .filter(file -> GATEWAY_CODE.matcher(read(file)).find()).map(root::relativize)).isEmpty();
        }
    }

    // [utest -> dsn~errors-with-codes-and-mitigations~1]
    @Test
    void theClassThatReadsTheGatewaysCodesOnlyRecognizesThem() throws IOException {
        final Path root = Path.of("..").toAbsolutePath().normalize();
        final List<Path> readers;
        try (Stream<Path> modules = Files.list(root)) {
            readers = modules.map(module -> module.resolve("src/main/java")).filter(Files::isDirectory)
                    .flatMap(GatewayCodesArchitectureTest::javaFiles)
                    .filter(file -> file.getFileName().toString().equals(READER)).toList();
        }
        assertThat(readers).as("the one class that reads the gateway's codes").hasSize(1);
        assertThat(read(readers.getFirst())).doesNotContain("ErrorMessage", "SemanticGraphException", "throw ");
    }

    private static Stream<Path> javaFiles(final Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList().stream();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
