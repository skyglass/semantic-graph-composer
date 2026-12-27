package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabases;

/** The build chooses the database's plugin by its parameter and records it with the migrations (ADR-33). */
// [utest -> dsn~sql-generated-by-a-module-per-database~1]
class DatabasePluginOfTheBuildTest {
    @Test
    void takesTheOnlyPluginOnTheBuildsClassPathAndTheConfiguredOne() {
        assertThat(SqlArtifacts.database("").product()).isEqualTo("PostgreSQL");
        assertThat(SqlArtifacts.database("postgresql").product()).isEqualTo("PostgreSQL");
    }

    @Test
    void refusesADatabaseNoPluginOfTheBuildGenerates() {
        assertThatThrownBy(() -> SqlArtifacts.database("Example")).isInstanceOfSatisfying(SemanticGraphException.class,
                refused -> assertThat(refused.code()).isEqualTo("E-SGR-SQL-11")).hasMessageContaining("Example")
                .hasMessageContaining("PostgreSQL");
    }

    @Test
    void recordsTheDatabaseInTheSourcesAndTheClassesOnce(@TempDir final Path project) throws IOException {
        final Path resources = project.resolve("resources");
        final Path classes = project.resolve("classes");
        final ModelReleases releases = new ModelReleases(resources, classes, "1.0.0", SqlArtifacts.database(""));
        releases.recordTheDatabase();
        assertThat(resources.resolve(SqlDatabases.BUILT_FOR)).hasContent("PostgreSQL");
        assertThat(classes.resolve(SqlDatabases.BUILT_FOR)).hasContent("PostgreSQL");
        final long written = Files.getLastModifiedTime(resources.resolve(SqlDatabases.BUILT_FOR)).toMillis();
        releases.recordTheDatabase();
        assertThat(Files.getLastModifiedTime(resources.resolve(SqlDatabases.BUILT_FOR)).toMillis()).isEqualTo(written);
    }
}
