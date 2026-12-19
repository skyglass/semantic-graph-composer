package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/**
 * Deletes leave tombstones only when no instance that reads without the mark may run: the release before the client's
 * has the mark too, or the application switched them on after its rollout (keep-a-deleted-aggregate-as-a-tombstone,
 * D4).
 */
class TombstoneRuleTest {
    private final SemanticGraphRepositories repositories = new SemanticGraphRepositories(null, SemanticModel.empty(),
            new PostgresqlDatabase(), Optional.empty());

    // [utest -> dsn~released-models-keep-their-schema-generation~1]
    @Test
    void leavesTombstonesWhenNoReleaseBeforeTheClientsRuns() {
        assertThat(this.repositories.leavesTombstones()).isTrue();
        assertThat(this.repositories.schemaGeneration(2).leavesTombstones()).as("tables without the mark").isFalse();
        assertThat(this.repositories.tombstones(false).leavesTombstones()).isFalse();
        assertThat(this.repositories.schemaGeneration(2).tombstones(true).leavesTombstones()).isFalse();
    }

    @Test
    void readsTheGenerationOfTheReleaseBeforeTheClientsFromTheReleasedModels() {
        assertThat(ReleaseUses.previousGeneration(releases("{\"release\": \"1\", \"version\": \"1.0\"}",
                "{\"release\": \"2\", \"version\": \"1.1\", \"schemaGeneration\": 3}"))).hasValue(1);
        assertThat(ReleaseUses.previousGeneration(releases("{\"release\": \"2\", \"schemaGeneration\": 3}",
                "{\"release\": \"3\", \"schemaGeneration\": 3}"))).hasValue(3);
        assertThat(ReleaseUses.previousGeneration(releases("{\"release\": \"1\", \"schemaGeneration\": 3}")))
                .isEmpty();    }

    private static ClassLoader releases(final String... models) {
        try {
            final Path root = Files.createTempDirectory("releases");
            final Path folder = root.resolve("META-INF/semantic-graph/releases");
            Files.createDirectories(folder);
            for (int index = 0; index < models.length; index++) {
                Files.writeString(folder.resolve("model-1." + index + ".json"), models[index]);
            }
            return new URLClassLoader(new URL[] { root.toUri().toURL() }, null);
        } catch (final MalformedURLException exception) {
            throw new IllegalStateException(exception);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
