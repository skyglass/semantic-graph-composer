package net.skycomposer.semanticgraph.gateway.switching;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.change.ModelVersion;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/**
 * Three releases of a small model and the Flyway migrations the build would generate for them, each release on a class
 * path of its own: release 1 creates a {@code Subscriber} with asynchronous writes and a synchronous {@code Notice};
 * release 2 deprecates {@code Subscriber.nickname} and adds {@code Notice.topic}; release 3 removes the nickname, a
 * breaking version.
 */
final class Releases implements AutoCloseable {
    /** The members release 2 leaves out of its statements: its client no longer uses the deprecated nickname. */
    static final Set<String> LEFT_OUT_BY_RELEASE_2 = Set.of("nickname");

    private final List<SemanticModel> models = List.of(model(false, false, true), model(true, true, true),
            model(true, false, false));
    private final List<Path> directories = new ArrayList<>();
    private final List<URLClassLoader> classPaths = new ArrayList<>();

    Releases() {
        try {
            SemanticModel released = SemanticModel.empty();
            final List<String> migrations = new ArrayList<>();
            final String[] versions = {"1.0", "1.1", "2.0"};
            for (int release = 1; release <= this.models.size(); release++) {
                final SemanticModel model = this.models.get(release - 1);
                final ModelChange change = ModelChange.between(released, model);
                if (!change.refused().isEmpty()) {
                    throw new IllegalStateException("Release " + release + " is refused: " + change.refused());
                }
                final ModelVersion version = ModelVersion.parse(versions[release - 1]);
                migrations.add(new PostgresqlDatabase().migration(change, version));
                final Path directory = Files.createTempDirectory("release-" + release);
                for (int earlier = 1; earlier <= release; earlier++) {
                    final Path migration = directory.resolve("db/migration/semanticgraph/V" + earlier
                            + "__semantic_graph_" + versions[earlier - 1].replace('.', '_') + ".sql");
                    Files.createDirectories(migration.getParent());
                    Files.writeString(migration, migrations.get(earlier - 1));
                }
                this.directories.add(directory);
                this.classPaths.add(new URLClassLoader(new URL[] {directory.toUri().toURL()},
                        Releases.class.getClassLoader()));
                released = model;
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param release a release, from 1
     * @return its semantic model
     */
    SemanticModel model(final int release) {
        return this.models.get(release - 1);
    }

    /**
     * @param release a release, from 1
     * @return the class path of its client, with the migrations of every release up to it
     */
    ClassLoader classPath(final int release) {
        return this.classPaths.get(release - 1);
    }

    @Override
    public void close() throws IOException {
        for (final URLClassLoader classPath : this.classPaths) {
            classPath.close();
        }
        for (final Path directory : this.directories) {
            try (var files = Files.walk(directory)) {
                for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
    }

    private static SemanticModel model(final boolean topic, final boolean deprecatedNickname, final boolean nickname) {
        final List<Attribute> subscriber = new ArrayList<>(List.of(new Attribute("name", Datatype.TEXT, false)));
        if (nickname) {
            subscriber.add(deprecatedNickname ? new Attribute("nickname", Datatype.TEXT, false, "2", "name")
                    : new Attribute("nickname", Datatype.TEXT, false));
        }
        subscriber.add(new Attribute("version", Datatype.BIGINT, true));
        final List<Attribute> notice = new ArrayList<>(List.of(new Attribute("text", Datatype.TEXT, false)));
        if (topic) {
            notice.add(new Attribute("topic", Datatype.TEXT, false));
        }
        return new SemanticModel("urn:example#", "ex", List.of(
                new Concept("Subscriber", "com.example.Subscriber", ConceptKind.AGGREGATE, "", "", List.of(),
                        new Attribute("subscriberId", Datatype.TEXT, true), subscriber, List.of(), List.of(), true,
                        "version"),
                new Concept("Notice", "com.example.Notice", ConceptKind.AGGREGATE, "", "", List.of(),
                        new Attribute("noticeId", Datatype.TEXT, true), notice, List.of(), List.of(), false)),
                List.of());
    }
}
