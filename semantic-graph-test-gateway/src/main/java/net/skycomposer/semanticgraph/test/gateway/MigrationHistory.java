package net.skycomposer.semanticgraph.test.gateway;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.api.output.MigrateResult;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;

/**
 * The history replay of a client application's generated migrations through the gateway (ADR-23, ADR-32): applied
 * from an empty schema, and from every earlier version with a row written into every table there, the migrations must
 * give the relational schema of the newest semantic model and keep every row. Each replay runs on a schema of its own.
 * <p>
 * Use it in a test of the application: {@code MigrationHistory.of(model, classLoader).assertReplays(gateway)}.
 */
public final class MigrationHistory {
    private final SemanticModel newest;
    private final ClassLoader classPath;

    private MigrationHistory(final SemanticModel newest, final ClassLoader classPath) {
        this.newest = newest;
        this.classPath = classPath;
    }

    /**
     * @param newest    the newest semantic model, the one the application was compiled with
     * @param classPath the class loader that finds the migrations at {@code db/migration/semanticgraph}
     * @return the history of the migrations
     */
    public static MigrationHistory of(final SemanticModel newest, final ClassLoader classPath) {
        return new MigrationHistory(newest, classPath);
    }

    /**
     * Replays the migrations and fails with every difference.
     *
     * @param gateway the gateway of the test
     * @return the Flyway versions the replays started from, {@code 0} for the empty schema
     * @throws AssertionError naming every replay whose schema differs from the newest model's or that lost a row
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    public List<String> assertReplays(final GatewayEnvironment gateway) {
        final List<String> problems = new ArrayList<>();
        final TestSchema reference = gateway.isolated("reference");
        execute(reference.dataSource(), new PostgresqlDatabase().relationalSchema(this.newest,
                Optional.of(reference.schema())));
        final Map<String, String> expected = columns(reference);

        final TestSchema empty = gateway.isolated("replay");
        final MigrateResult all = SemanticGraphMigrations.apply(empty.dataSource(), Optional.of(empty.schema()),
                this.classPath);
        final List<String> versions = all.migrations.stream().map(migration -> migration.version).toList();
        compare("from an empty schema", expected, columns(empty), problems);

        final List<String> started = new ArrayList<>(List.of("0"));
        for (final String version : versions.subList(0, Math.max(0, versions.size() - 1))) {
            final TestSchema schema = gateway.isolated("replay");
            SemanticGraphMigrations.apply(schema.dataSource(), Optional.of(schema.schema()), this.classPath,
                    Optional.of(version));
            final List<Row> rows = writeARowIntoEveryTable(schema);
            SemanticGraphMigrations.apply(schema.dataSource(), Optional.of(schema.schema()), this.classPath);
            final String from = "from version " + version;
            compare(from, expected, columns(schema), problems);
            for (final Row row : rows) {
                if (!row.isStillThere(schema)) {
                    problems.add(from + ": the row written into " + row.table() + " at version " + version
                            + " is gone");
                }
            }
            started.add(version);
        }
        if (!problems.isEmpty()) {
            throw new AssertionError("The migrations do not replay to the newest semantic model:\n  "
                    + String.join("\n  ", problems));
        }
        return started;
    }

    private static void compare(final String replay, final Map<String, String> expected,
            final Map<String, String> actual, final List<String> problems) {
        final TreeSet<String> names = new TreeSet<>(expected.keySet());
        names.addAll(actual.keySet());
        for (final String column : names) {
            final String want = expected.get(column);
            final String have = actual.get(column);
            if (want == null) {
                problems.add(replay + ": " + column + " is there, but the newest model has no such column");
            } else if (have == null) {
                problems.add(replay + ": " + column + " is missing");
            } else if (!want.equals(have)) {
                problems.add(replay + ": " + column + " is " + have + ", the newest model has " + want);
            }
        }
    }

    /** @return every column of the schema's tables but the history table's, with its type and nullability */
    private static Map<String, String> columns(final TestSchema schema) {
        final Map<String, String> columns = new TreeMap<>();
        query(schema.dataSource(), "SELECT table_name, column_name, data_type, is_nullable FROM information_schema.columns"
                + " WHERE table_schema = ? AND table_name <> ?", List.of(schema.schema(),
                        SemanticGraphMigrations.HISTORY_TABLE), row -> columns.put(row.getString(1) + "."
                                + row.getString(2), row.getString(3) + ("YES".equals(row.getString(4)) ? " NULL"
                                        : " NOT NULL")));
        return columns;
    }

    private static List<Row> writeARowIntoEveryTable(final TestSchema schema) {
        final Map<String, List<Column>> tables = new TreeMap<>();
        query(schema.dataSource(), "SELECT c.table_name, c.column_name, c.data_type, c.is_nullable,"
                + " EXISTS (SELECT 1 FROM information_schema.key_column_usage k JOIN information_schema.table_constraints t"
                + " ON t.constraint_name = k.constraint_name AND t.table_schema = k.table_schema"
                + " WHERE t.constraint_type = 'PRIMARY KEY' AND k.table_schema = c.table_schema"
                + " AND k.table_name = c.table_name AND k.column_name = c.column_name)"
                + " FROM information_schema.columns c WHERE c.table_schema = ? AND c.table_name <> ?"
                + " ORDER BY c.table_name, c.ordinal_position", List.of(schema.schema(),
                        SemanticGraphMigrations.HISTORY_TABLE), row -> tables.computeIfAbsent(row.getString(1),
                                table -> new ArrayList<>()).add(new Column(row.getString(2), row.getString(3),
                                        "NO".equals(row.getString(4)), row.getBoolean(5))));
        final List<Row> rows = new ArrayList<>();
        for (final Map.Entry<String, List<Column>> table : tables.entrySet()) {
            final List<Column> written = table.getValue().stream().filter(column -> column.key() || column.required())
                    .toList();
            final Row row = new Row(schema.schema(), table.getKey(), table.getValue().stream().filter(Column::key)
                    .toList());
            update(schema.dataSource(), "INSERT INTO " + row.qualified() + " (" + String.join(", ", written.stream()
                    .map(column -> quote(column.name())).toList()) + ") VALUES (" + String.join(", ", written.stream()
                            .map(Column::parameter).toList()) + ")", written.stream().map(Column::value).toList());
            rows.add(row);
        }
        return rows;
    }

    /**
     * A column of a replayed table.
     *
     * @param name     its name
     * @param type     its PostgreSQL data type
     * @param required whether it is {@code NOT NULL}
     * @param key      whether it is part of the primary key
     */
    private record Column(String name, String type, boolean required, boolean key) {
        String parameter() {
            return "CAST(? AS " + this.type + ")";
        }

        String value() {
            return switch (this.type) {
                case "smallint", "integer", "bigint", "numeric", "real", "double precision" -> "7";
                case "boolean" -> "true";
                case "date" -> "2026-01-01";
                case "timestamp with time zone", "timestamp without time zone" -> "2026-01-01 00:00:00";
                case "uuid" -> UUID.nameUUIDFromBytes(this.name.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                        .toString();
                case "json", "jsonb" -> "{}";
                default -> "history-" + this.name;
            };
        }
    }

    /**
     * A row written into a table at an earlier version, found again by its primary key.
     *
     * @param schema the schema
     * @param table  the table
     * @param key    the columns of its primary key
     */
    private record Row(String schema, String table, List<Column> key) {
        String qualified() {
            return quote(this.schema) + "." + quote(this.table);
        }

        boolean isStillThere(final TestSchema replay) {
            final boolean[] exists = {false};
            query(replay.dataSource(), "SELECT 1 FROM information_schema.tables WHERE table_schema = ? AND table_name = ?",
                    List.of(this.schema, this.table), row -> exists[0] = true);
            if (!exists[0]) {
                // A later version removed a deprecated relationship's link table.
                return true;
            }
            final boolean[] found = {false};
            query(replay.dataSource(), "SELECT 1 FROM " + qualified() + " WHERE " + String.join(" AND ", this.key
                    .stream().map(column -> quote(column.name()) + " = " + column.parameter()).toList()),
                    this.key.stream().map(Column::value).toList(), row -> found[0] = true);
            return found[0];
        }
    }

    /** Reads one row of a result. */
    @FunctionalInterface
    private interface RowReader {
        void read(ResultSet row) throws SQLException;
    }

    private static void query(final DataSource dataSource, final String sql, final List<String> parameters,
            final RowReader reader) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.size(); index++) {
                statement.setString(index + 1, parameters.get(index));
            }
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    reader.read(rows);
                }
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException("The history replay cannot run: " + sql, exception);
        }
    }

    private static void update(final DataSource dataSource, final String sql, final List<String> parameters) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.size(); index++) {
                statement.setString(index + 1, parameters.get(index));
            }
            statement.executeUpdate();
        } catch (final SQLException exception) {
            throw new IllegalStateException("The history replay cannot write: " + sql, exception);
        }
    }

    private static void execute(final DataSource dataSource, final List<String> statements) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException("The history replay cannot create the newest schema.", exception);
        }
    }

    private static String quote(final String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }
}
