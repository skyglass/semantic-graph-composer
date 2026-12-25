package net.skycomposer.semanticgraph.maven;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ChangeKind;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep;
import net.skycomposer.semanticgraph.model.change.ModelVersion;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabases;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * The released semantic models of an application and their Flyway migrations (ADR-23), kept in its sources so that
 * the developer commits them:
 * <ul>
 * <li>{@code META-INF/semantic-graph/releases/model-<major>.<minor>.json}: a model as the application released it;</li>
 * <li>{@code db/migration/semanticgraph/V<n>__semantic_graph_<major>_<minor>.sql}: the migration to that model, only
 * for a version that changes the tables, {@code V1} the whole relational schema;</li>
 * <li>{@code META-INF/semantic-graph/releases/uses-<release>.json}: the uses of deprecated members in a release's
 * code, possibly none; it also records that the release exists.</li>
 * </ul>
 * The files of the application's current release are pending: the build writes them again while the release is the
 * same. The files of an earlier release are never written again, and the build fails when they no longer agree.
 */
public final class ModelReleases {
    /** Where the released models are, below the resources. */
    public static final String MODELS = "META-INF/semantic-graph/releases";

    private static final Pattern MODEL_FILE = Pattern.compile("model-([0-9]+\\.[0-9]+)\\.json");
    private static final Pattern USES_FILE = Pattern.compile("uses-(.+)\\.json");
    private static final Pattern APPLIED_FILE = Pattern.compile("applied-(.+)\\.json");
    private static final char BYTE_ORDER_MARK = (char) 0xFEFF;
    private static final Pattern MIGRATION_FILE = Pattern.compile("V([0-9]+)__semantic_graph_([0-9]+)_([0-9]+)\\.sql");
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final Path resources;
    private final Path classes;
    private final String release;
    private final SqlDatabase database;

    /**
     * @param resources the resources of the application's sources, which keep the released files
     * @param classes   the compiled classes, which receive them
     * @param release   the application's release, its version without {@code -SNAPSHOT}
     */
    public ModelReleases(final Path resources, final Path classes, final String release) {
        this(resources, classes, release, SqlDatabases.choose(SqlDatabases.onTheClassPath(
                ModelReleases.class.getClassLoader()), "", Optional::empty));
    }

    /**
     * @param resources the resources of the application's sources, which keep the released files
     * @param classes   the compiled classes, which receive them
     * @param release   the application's release, its version without {@code -SNAPSHOT}
     * @param database  the plugin that writes the migrations
     */
    public ModelReleases(final Path resources, final Path classes, final String release, final SqlDatabase database) {
        this.resources = resources;
        this.classes = classes;
        this.release = release.replaceFirst("-SNAPSHOT$", "");
        this.database = database;
    }

    /**
     * Records the database the migrations are generated for, in the sources and the compiled classes, so the
     * application refuses to start on another one (`E-SGR-SPR-31`).
     */
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public void recordTheDatabase() {
        for (final Path root : List.of(this.resources, this.classes)) {
            final Path record = root.resolve(SqlDatabases.BUILT_FOR);
            final String content = this.database.product() + "\n";
            try {
                if (!Files.isRegularFile(record) || !Files.readString(record).equals(content)) {
                    Files.createDirectories(record.getParent());
                    Files.writeString(record, content);
                }
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    /**
     * A semantic model as an application release has it.
     *
     * @param release          the application's release
     * @param version          the model's version
     * @param schemaGeneration the schema generation its migration was written with (ADR-39); null in a file released
     *                         before the generation was recorded, which is generation 1
     * @param model            the model
     */
    public record ReleasedModel(String release, String version, Integer schemaGeneration, SemanticModel model) {
        /** @return the model's version */
        public ModelVersion modelVersion() {
            return ModelVersion.parse(this.version);
        }

        /** @return the schema generation of its migration, 1 when the file does not record one */
        public int generation() {
            return this.schemaGeneration == null ? 1 : this.schemaGeneration;
        }
    }

    /**
     * What the build released.
     *
     * @param kind      the kind of the change from the last earlier release
     * @param version   the compiled model's version; empty when there is no model to release
     * @param model     the file of the released model; empty when nothing changed
     * @param migration the migration file; empty when the tables stay as they are
     */
    public record Outcome(ChangeKind kind, Optional<ModelVersion> version, Optional<Path> model,
            Optional<Path> migration) {
    }

    /**
     * The uses of deprecated members in an application release's own code.
     *
     * @param release the application's release
     * @param uses    the uses by member, {@code Concept.member}
     */
    public record ReleasedUses(String release, Map<String, List<String>> uses) {
    }

    /**
     * Releases the compiled model, with no uses of deprecated members.
     *
     * @param compiled the compiled semantic model
     * @return what was released
     * @throws ModelReleaseException with every refused change, or a released migration that no longer agrees
     */
    public Outcome release(final SemanticModel compiled) {
        return release(compiled, Map.of());
    }

    /**
     * Releases the compiled model: checks the files of the earlier releases, writes the current release's model and
     * migration again when the compiled model differs from the last earlier release, and copies them into the
     * classes.
     *
     * @param compiled the compiled semantic model
     * @param uses     the uses of its deprecated members in this release's code ({@link DeprecatedUses}), kept as
     *                 {@code uses-<release>.json}
     * @return what was released
     * @throws ModelReleaseException with every refused change, a removal of a member the last earlier release still
     *                               used, or a released migration that no longer agrees
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    public Outcome release(final SemanticModel compiled, final Map<String, List<String>> uses) {
        final List<ReleasedModel> releasedModels = releasedModels();
        final List<ReleasedModel> earlier = releasedModels.stream().filter(model -> !model.release().equals(this.release))
                .toList();
        final List<String> problems = new ArrayList<>(checkReleasedMigrations(earlier));
        final Map<String, Integer> applied = appliedMigrations(problems);
        final List<Path> pending = pendingMigrations(releasedModels);
        final Optional<ReleasedModel> base = earlier.isEmpty() ? Optional.empty() : Optional.of(earlier.getLast());
        final ModelChange change = ModelChange.between(base.map(ReleasedModel::model).orElse(SemanticModel.empty()),
                compiled);
        final int releasedGeneration = base.map(ReleasedModel::generation).orElse(SqlDatabase.SCHEMA_GENERATION);
        final List<String> schemaChange = this.database.schemaChange(change, Optional.empty(), releasedGeneration,
                SqlDatabase.SCHEMA_GENERATION);
        // A newer schema generation of an unchanged model still needs its migration: a compatible version (ADR-39).
        final ChangeKind kind = change.kind() == ChangeKind.UNCHANGED && releasedGeneration < SqlDatabase.SCHEMA_GENERATION
                && !schemaChange.isEmpty() ? ChangeKind.COMPATIBLE : change.kind();
        problems.addAll(change.refused());
        problems.addAll(removalsStillUsed(change));
        final boolean released = !(kind == ChangeKind.UNCHANGED || base.isEmpty() && compiled.concepts().stream()
                .noneMatch(Concept::stored));
        final ModelVersion next = base.map(model -> model.modelVersion().next(kind)).orElse(ModelVersion.FIRST);
        final Optional<String> nextName = released && (base.isEmpty() || !schemaChange.isEmpty())
                ? Optional.of(migrationName(migrations(this.resources).size() - pending.size() + 1, next))
                : Optional.empty();
        final Optional<String> nextScript = nextName.map(name -> this.database.migration(change, next, releasedGeneration,
                SqlDatabase.SCHEMA_GENERATION));
        problems.addAll(rewritesOfApplied(pending, applied, nextName, nextScript));
        if (!problems.isEmpty()) {
            throw new ModelReleaseException(problems);
        }
        removePending(releasedModels);
        if (base.isPresent() || compiled.concepts().stream().anyMatch(Concept::stored)) {
            writeUses(uses);
        }
        if (!released) {
            return new Outcome(kind, base.map(ReleasedModel::modelVersion), Optional.empty(), Optional.empty());
        }
        final Path model = write(MODELS + "/model-" + next + ".json", JSON.writeValueAsString(new ReleasedModel(
                this.release, next.toString(), SqlDatabase.SCHEMA_GENERATION, compiled)) + "\n");
        final Optional<Path> migration = nextName.map(name -> write(SqlArtifacts.MIGRATIONS + "/" + name,
                nextScript.orElseThrow()));
        return new Outcome(kind, Optional.of(next), Optional.of(model), migration);
    }

    /** @return the migrations of the current release, which this build writes again */
    private List<Path> pendingMigrations(final List<ReleasedModel> released) {
        final List<ModelVersion> versions = released.stream().filter(model -> model.release().equals(this.release))
                .map(ReleasedModel::modelVersion).toList();
        return migrations(this.resources).stream().filter(migration -> versions.contains(versionOf(migration)))
                .toList();
    }

    /**
     * Reads what deployments applied: {@code applied-<release>.json} beside the released models, written by a
     * deployment after Flyway ran, with each applied migration's Flyway checksum.
     *
     * @param problems receives a record that cannot be read
     * @return the applied migrations by file name, with their checksums
     */
    private Map<String, Integer> appliedMigrations(final List<String> problems) {
        final Map<String, Integer> applied = new TreeMap<>();
        final Path folder = this.resources.resolve(MODELS);
        if (!Files.isDirectory(folder)) {
            return applied;
        }
        try (Stream<Path> files = Files.list(folder)) {
            for (final Path file : files.filter(path -> APPLIED_FILE.matcher(path.getFileName().toString()).matches())
                    .sorted().toList()) {
                try {
                    final JsonNode migrations = JSON.readTree(Files.readString(file)).get("migrations");
                    if (migrations == null || !migrations.isObject()) {
                        throw new IllegalArgumentException("it has no object \"migrations\"");
                    }
                    for (final Map.Entry<String, JsonNode> entry : migrations.properties()) {
                        if (!entry.getValue().isInt()) {
                            throw new IllegalArgumentException("the checksum of " + entry.getKey()
                                    + " is no integer");
                        }
                        applied.put(entry.getKey(), entry.getValue().intValue());
                    }
                } catch (final IllegalArgumentException | JacksonException exception) {
                    problems.add(ErrorMessage.of("E-SGR-MIG-11", "The record of the migrations a deployment applied, "
                            + file.getFileName() + ", cannot be read: " + exception.getMessage() + ".",
                            "Restore it from version control, or let the deployment write it again when it starts; "
                                    + "never edit it by hand."));
                }
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return applied;
    }

    /**
     * A migration of the current release that a deployment applied is never written differently, nor removed: Flyway
     * would refuse that deployment's next start.
     */
    private List<String> rewritesOfApplied(final List<Path> pending, final Map<String, Integer> applied,
            final Optional<String> nextName, final Optional<String> nextScript) {
        final List<String> problems = new ArrayList<>();
        for (final Path migration : pending) {
            final String name = migration.getFileName().toString();
            final Integer checksum = applied.get(name);
            if (checksum == null || nextName.equals(Optional.of(name))
                    && checksum == flywayChecksum(nextScript.orElseThrow())) {
                continue;
            }
            problems.add(ErrorMessage.of("E-SGR-MIG-10", "The migration " + name + " of release " + this.release
                    + ", still in development, was applied by a deployment, and this build would "
                    + (nextName.equals(Optional.of(name)) ? "change" : "remove") + " it; Flyway refuses that "
                    + "deployment's next start when a migration changed after it ran.",
                    "Raise the release (semanticGraph.release) so that the change becomes the next migration; or, "
                            + "when the deployment is a development one whose data may go, reset the database of "
                            + "that deployment and delete its applied-<release>.json."));
        }
        return problems;
    }

    /**
     * @param script a migration
     * @return its checksum as Flyway computes it: the CRC-32 of its lines without line breaks, without a byte order mark
     */
    static int flywayChecksum(final String script) {
        final CRC32 crc = new CRC32();
        try (BufferedReader lines = new BufferedReader(new StringReader(script))) {
            String line = lines.readLine();
            if (line != null && !line.isEmpty() && line.charAt(0) == BYTE_ORDER_MARK) {
                line = line.substring(1);
            }
            while (line != null) {
                crc.update(line.getBytes(StandardCharsets.UTF_8));
                line = lines.readLine();
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return (int) crc.getValue();
    }

    /** A release removes only what the last earlier release no longer used: its instances run during the switch. */
    private List<String> removalsStillUsed(final ModelChange change) {
        final Optional<ReleasedUses> last = lastEarlierUses();
        if (last.isEmpty()) {
            return List.of();
        }
        final List<String> problems = new ArrayList<>();
        for (final ModelChangeStep step : change.steps()) {
            final String name = switch (step) {
                case ModelChangeStep.RemoveAttribute remove -> remove.attribute().name();
                case ModelChangeStep.RemoveRelationship remove -> remove.relation().name();
                default -> null;
            };
            if (name == null) {
                continue;
            }
            final String member = step.concept().name() + "." + name;
            final List<String> used = last.get().uses().getOrDefault(member, List.of());
            if (!used.isEmpty()) {
                problems.add(ErrorMessage.of("E-SGR-MIG-7", "The compiled semantic model removes " + member
                        + ", which release " + last.get().release() + " still used: " + String.join(", ", used)
                        + ".", "Release a version whose code and native queries no longer use " + member
                                + ", then remove it: the instances of release " + last.get().release()
                                + " still run while the next release rolls out. SQL built at run time is not checked."));
            }
        }
        return problems;
    }

    /** @return the uses of the last application release before the current one; empty when it recorded none */
    private Optional<ReleasedUses> lastEarlierUses() {
        final TreeSet<String> releases = new TreeSet<>(ModelReleases::compareReleases);
        releasedModels().forEach(model -> releases.add(model.release()));
        final Map<String, ReleasedUses> uses = new HashMap<>();
        final Path folder = this.resources.resolve(MODELS);
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                for (final Path file : files.filter(path -> USES_FILE.matcher(path.getFileName().toString())
                        .matches()).toList()) {
                    final ReleasedUses released = JSON.readValue(Files.readString(file), ReleasedUses.class);
                    uses.put(released.release(), released);
                    releases.add(released.release());
                }
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
        final String last = releases.lower(this.release);
        return last == null ? Optional.empty() : Optional.ofNullable(uses.get(last));
    }

    /**
     * @param first  an application release, such as {@code 1.10.0}
     * @param second another
     * @return their order, by number where both parts are numbers
     */
    static int compareReleases(final String first, final String second) {
        final String[] a = first.split("[.-]");
        final String[] b = second.split("[.-]");
        for (int index = 0; index < Math.min(a.length, b.length); index++) {
            final int order = a[index].matches("[0-9]+") && b[index].matches("[0-9]+")
                    ? Long.compare(Long.parseLong(a[index]), Long.parseLong(b[index])) : a[index].compareTo(b[index]);
            if (order != 0) {
                return order;
            }
        }
        return Integer.compare(a.length, b.length);
    }

    private void writeUses(final Map<String, List<String>> uses) {
        final String relative = MODELS + "/uses-" + this.release + ".json";
        for (final Path root : List.of(this.resources, this.classes)) {
            delete(root.resolve(relative));
        }
        write(relative, JSON.writeValueAsString(new ReleasedUses(this.release, new TreeMap<>(uses))) + "\n");
    }

    /** @return the released models of the sources, oldest first */
    public List<ReleasedModel> releasedModels() {
        final Path folder = this.resources.resolve(MODELS);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> MODEL_FILE.matcher(file.getFileName().toString()).matches())
                    .map(ModelReleases::read).sorted(Comparator.comparing(ReleasedModel::modelVersion)).toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static ReleasedModel read(final Path file) {
        try {
            return JSON.readValue(Files.readString(file), ReleasedModel.class);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * A released migration never changes: Flyway refuses one whose checksum changed after it ran. A released migration
     * that is missing is written again from its released models, the same file byte for byte.
     */
    private List<String> checkReleasedMigrations(final List<ReleasedModel> earlier) {
        final List<String> problems = new ArrayList<>();
        SemanticModel previous = SemanticModel.empty();
        int previousGeneration = 1;
        int number = 0;
        for (final ReleasedModel model : earlier) {
            final ModelVersion version = model.modelVersion();
            final ModelChange change = ModelChange.between(previous, model.model());
            final boolean migrates = previous.concepts().isEmpty() || !this.database.schemaChange(change, Optional.empty(),
                    previousGeneration, model.generation()).isEmpty();
            final Optional<Path> file = migrations(this.resources).stream()
                    .filter(migration -> version.equals(versionOf(migration))).findFirst();
            // [impl -> dsn~released-models-keep-their-schema-generation~1]
            final String expected = this.database.migration(change, version, previousGeneration, model.generation());
            if (migrates) {
                number++;
            }
            if (file.isEmpty() && migrates) {
                write(SqlArtifacts.MIGRATIONS + "/" + migrationName(number, version), expected);
            }
            if (file.isPresent()) {
                final String found = readString(file.get());
                if (!expected.equals(found)) {
                    problems.add(ErrorMessage.of("E-SGR-MIG-6", "The released migration " + file.get().getFileName()
                            + " differs from what its released models give, " + firstDifference(expected, found) + ".",
                            "Restore the released files from version control: Flyway refuses a migration that changed "
                                    + "after it ran. If a new version of the library writes it differently, report "
                                    + "that as a defect of the library."));
                }
            }
            previous = model.model();
            previousGeneration = model.generation();
        }
        return problems;
    }

    static String firstDifference(final String expected, final String found) {
        final String[] want = expected.split("\n", -1);
        final String[] have = found.split("\n", -1);
        for (int line = 0; line < Math.max(want.length, have.length); line++) {
            final String a = line < want.length ? want[line] : "<end of file>";
            final String b = line < have.length ? have[line] : "<end of file>";
            if (!a.equals(b)) {
                return "at line " + (line + 1) + ": expected '" + a + "' but found '" + b + "'";
            }
        }
        return "in its line endings";
    }

    private void removePending(final List<ReleasedModel> released) {
        for (final ReleasedModel model : released) {
            if (model.release().equals(this.release)) {
                final ModelVersion version = model.modelVersion();
                for (final Path root : List.of(this.resources, this.classes)) {
                    delete(root.resolve(MODELS + "/model-" + version + ".json"));
                    migrations(root).stream().filter(migration -> version.equals(versionOf(migration)))
                            .forEach(ModelReleases::delete);
                }
            }
        }
    }

    private static List<Path> migrations(final Path root) {
        final Path folder = root.resolve(SqlArtifacts.MIGRATIONS);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> MIGRATION_FILE.matcher(file.getFileName().toString()).matches()).sorted()
                    .toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static ModelVersion versionOf(final Path migration) {
        final Matcher matcher = MIGRATION_FILE.matcher(migration.getFileName().toString());
        if (!matcher.matches()) {
            throw new IllegalArgumentException(migration + " is no migration of the semantic graph composer.");
        }
        return new ModelVersion(Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
    }

    /**
     * @param number  the Flyway version of the migration
     * @param version the model version it migrates to
     * @return the migration's file name
     */
    static String migrationName(final int number, final ModelVersion version) {
        return "V" + number + "__semantic_graph_" + version.major() + "_" + version.minor() + ".sql";
    }

    private Path write(final String relative, final String content) {
        try {
            for (final Path root : List.of(this.classes, this.resources)) {
                final Path file = root.resolve(relative);
                Files.createDirectories(file.getParent());
                Files.writeString(file, content, StandardCharsets.UTF_8);
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return this.resources.resolve(relative);
    }

    private static String readString(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void delete(final Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
