package net.skycomposer.moneytrail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import net.skycomposer.semanticgraph.test.GoldenFile;

/** The annotated model generated from doc/model.md is the reviewed one of the golden files. */
class GeneratedModelGoldenTest {
    private static final Path GENERATED = Path.of("target/generated-sources/semantic-graph");
    private static final Path GOLDEN = Path.of("src/test/resources/golden");

    @Test
    void theGeneratedModelMatchesItsGoldenFiles() throws IOException {
        final List<Path> generated = sources(GENERATED);
        assertThat(generated).as("the generated sources").isEqualTo(sources(GOLDEN));
        for (final Path source : generated) {
            GoldenFile.assertMatches(GOLDEN.resolve(source), Files.readString(GENERATED.resolve(source)));
        }
    }

    private static List<Path> sources(final Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).map(root::relativize).sorted().toList();
        }
    }
}
