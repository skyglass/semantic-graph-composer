package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GoldenFileTest {
    @TempDir
    Path directory;

    // [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Test
    void failsAChangedStatementWithAReadableDifference() throws IOException {
        final Path golden = this.directory.resolve("schema.sql");
        Files.writeString(golden, "CREATE TABLE a (id TEXT);\nCREATE TABLE b (id TEXT);\nCREATE TABLE c (id TEXT);\n");

        assertThatThrownBy(() -> GoldenFile.assertMatches(golden, "CREATE TABLE a (id TEXT);\n"
                + "CREATE TABLE b (id UUID);\nCREATE TABLE c (id TEXT);\n", false))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("(- golden, + generated)")
                .hasMessageContaining("   2 - CREATE TABLE b (id TEXT);")
                .hasMessageContaining("   2 - CREATE TABLE b (id TEXT);\n   2 + CREATE TABLE b (id UUID);")
                .hasMessageContaining("   1   CREATE TABLE a (id TEXT);")
                .hasMessageContaining("-Dgolden.update=true");
    }

    @Test
    void acceptsTheSameTextWithOtherLineEndings() throws IOException {
        final Path golden = this.directory.resolve("schema.sql");
        Files.writeString(golden, "CREATE TABLE a (id TEXT);\n");

        GoldenFile.assertMatches(golden, "CREATE TABLE a (id TEXT);\r\n", false);
    }

    @Test
    void asksToWriteAMissingGoldenFile() {
        assertThatThrownBy(() -> GoldenFile.assertMatches(this.directory.resolve("missing.sql"), "x", false))
                .hasMessageContaining("is missing").hasMessageContaining("-Dgolden.update=true");
    }

    @Test
    void writesTheGoldenFileWhenAskedTo() throws IOException {
        final Path golden = this.directory.resolve("new").resolve("schema.sql");

        GoldenFile.assertMatches(golden, "CREATE TABLE a (id TEXT);", true);

        assertThat(Files.readString(golden)).isEqualTo("CREATE TABLE a (id TEXT);\n");
    }

    @Test
    void showsOnlyTheChangedLinesWithTheirContext() {
        final String difference = GoldenFile.difference("1\n2\n3\n4\n5\n6\n7\n8\n9\n", "1\n2\n3\n4\n5\n6\n7\n8\nnine\n");

        assertThat(difference).doesNotContain("   1   1").contains("   7   7").contains("   9 - 9\n   9 + nine\n").doesNotContain("  10");
    }
}
