package net.skycomposer.semanticgraph.maven;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * What the build makes of the compiled semantic model with the module of the database (ADR-33): the Flyway migration of
 * its relational schema, and the check of the application's native analytical queries.
 */
public final class SqlArtifacts {
    /** Where the migration goes in the compiled classes, a Flyway location of the library's own (ADR-23). */
    public static final String MIGRATIONS = "db/migration/semanticgraph";
    /** The first migration: the whole relational schema of the model. */
    public static final String FIRST_MIGRATION = MIGRATIONS + "/V1__semantic_graph.sql";
    /** Where the native analytical queries are, one {@code <name>.sql} each, on the class path. */
    public static final String QUERIES = "semanticgraph/queries";

    private static final SqlDatabase DATABASE = new PostgresqlDatabase();

    private SqlArtifacts() {
    }

    /**
     * @param classes the compiled classes of the project
     * @return the semantic model the annotation processor put there; empty when it put none
     */
    public static SemanticModel compiledModel(final Path classes) {
        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, null)) {
            return SemanticModels.load(loader);
        } catch (final MalformedURLException exception) {
            throw new IllegalArgumentException(exception);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param classes the compiled classes of the project
     * @param model   its semantic model
     * @return the migration written, or empty when the model stores no concept
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public static Optional<Path> writeMigration(final Path classes, final SemanticModel model) {
        if (model.concepts().stream().noneMatch(Concept::stored)) {
            return Optional.empty();
        }
        final Path migration = classes.resolve(FIRST_MIGRATION);
        try {
            Files.createDirectories(migration.getParent());
            final String script = DATABASE.migration(model);
            if (!Files.exists(migration) || !Files.readString(migration).equals(script)) {
                Files.writeString(migration, script, StandardCharsets.UTF_8);
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return Optional.of(migration);
    }

    /**
     * @param model   the semantic model
     * @param queries the folder of the native queries; a missing folder has none
     * @return every problem of every query, in the order of their names
     */
    public static List<String> checkNativeQueries(final SemanticModel model, final Path queries) {
        final List<String> problems = new ArrayList<>();
        if (!Files.isDirectory(queries)) {
            return problems;
        }
        try (Stream<Path> files = Files.list(queries)) {
            for (final Path query : files.filter(file -> file.toString().endsWith(".sql")).sorted().toList()) {
                final String name = query.getFileName().toString().replaceFirst("\\.sql$", "");
                problems.addAll(DATABASE.checkNativeQuery(model, name, Files.readString(query)));
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return problems;
    }
}
