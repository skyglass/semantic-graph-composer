package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * The catalog reads a schema reader needs, each read through the gateway's JDBC driver before the reader uses them
 * (derive-the-semantic-model-from-an-existing-database-schema, R3a): tables, columns, primary keys, foreign keys, unique
 * and {@code CHECK ... IN} constraints, through {@link DatabaseMetaData} and through plain {@code SELECT}s on
 * {@code information_schema} and {@code pg_constraint}. A read the gateway refuses or answers differently from
 * PostgreSQL is a gateway finding: the driver answers no foreign keys (GF-2, R3b), so the reader uses the
 * {@code SELECT}s, which run on demand with {@code -Dtest.excludeTags=none -Dgroups=gateway-finding}.
 */
// [itest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
@SemanticGraphTest(schema = "catalog")
class CatalogThroughTheGatewayIT {
    private static TestSchema schema;
    private static JdbcTemplate rows;

    @BeforeAll
    static void createASchemaWithKeysAndChecks(final TestSchema created) throws SQLException {
        schema = created;
        try (Connection connection = schema.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + table("customer") + " (customer_id text PRIMARY KEY,"
                    + " email text UNIQUE, tier text NOT NULL CHECK (tier IN ('basic', 'premium')))");
            statement.execute("CREATE TABLE " + table("purchase") + " (purchase_id text PRIMARY KEY,"
                    + " customer_id text REFERENCES " + table("customer") + " (customer_id), total numeric(12, 2))");
        }
        rows = new JdbcTemplate(schema.dataSource());
    }

    @Test
    @DisplayName("DatabaseMetaData answers the tables, columns, and primary keys")
    void metadataOfTablesColumnsAndKeys() throws SQLException {
        try (Connection connection = schema.dataSource().getConnection()) {
            final DatabaseMetaData metadata = connection.getMetaData();
            assertThat(names(metadata.getTables(null, schema.schema(), "%", new String[] { "TABLE" }), "TABLE_NAME"))
                    .containsExactlyInAnyOrder("customer", "purchase");
            assertThat(names(metadata.getColumns(null, schema.schema(), "customer", "%"), "COLUMN_NAME"))
                    .containsExactly("customer_id", "email", "tier");
            assertThat(names(metadata.getPrimaryKeys(null, schema.schema(), "purchase"), "COLUMN_NAME"))
                    .containsExactly("purchase_id");
        }
    }

    @Test
    @Tag("pending")
    @Tag("gateway-finding")
    @DisplayName("GF-2, seen on gateway 7d81688: DatabaseMetaData answers the foreign keys")
    void metadataOfForeignKeys() throws SQLException {
        try (Connection connection = schema.dataSource().getConnection()) {
            assertThat(names(connection.getMetaData().getImportedKeys(null, schema.schema(), "purchase"),
                    "FKCOLUMN_NAME")).containsExactly("customer_id");
        }
    }

    @Test
    @DisplayName("information_schema answers the columns with their types and nullability")
    void columnsFromInformationSchema() {
        assertThat(rows.queryForList("SELECT column_name, data_type, is_nullable FROM information_schema.columns"
                + " WHERE table_schema = ? AND table_name = 'customer' ORDER BY ordinal_position", schema.schema()))
                .extracting(row -> row.get("column_name") + ":" + row.get("data_type") + ":" + row.get("is_nullable"))
                .containsExactly("customer_id:text:NO", "email:text:YES", "tier:text:NO");
    }

    @Test
    @DisplayName("information_schema answers the foreign keys with their referenced table and column")
    void foreignKeysFromInformationSchema() {
        assertThat(rows.queryForList("SELECT kcu.table_name, kcu.column_name, ccu.table_name AS target_table,"
                + " ccu.column_name AS target_column FROM information_schema.table_constraints tc"
                + " JOIN information_schema.key_column_usage kcu ON kcu.constraint_name = tc.constraint_name"
                + " AND kcu.constraint_schema = tc.constraint_schema"
                + " JOIN information_schema.constraint_column_usage ccu ON ccu.constraint_name = tc.constraint_name"
                + " AND ccu.constraint_schema = tc.constraint_schema"
                + " WHERE tc.constraint_type = 'FOREIGN KEY' AND tc.table_schema = ?", schema.schema()))
                .extracting(row -> row.get("table_name") + "." + row.get("column_name") + "->" + row.get("target_table")
                        + "." + row.get("target_column"))
                .containsExactly("purchase.customer_id->customer.customer_id");
    }

    @Test
    @DisplayName("pg_constraint answers the unique and check constraints with their definitions")
    void uniqueAndCheckFromPgConstraint() {
        final List<Map<String, Object>> constraints = rows.queryForList("SELECT c.contype::text AS kind,"
                + " t.relname AS table_name, pg_get_constraintdef(c.oid) AS definition FROM pg_constraint c"
                + " JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace"
                + " WHERE n.nspname = ? AND c.contype IN ('u', 'c') ORDER BY c.contype", schema.schema());
        assertThat(constraints).extracting(row -> row.get("kind") + ":" + row.get("table_name") + ":"
                + row.get("definition")).containsExactly(
                        "c:customer:CHECK ((tier = ANY (ARRAY['basic'::text, 'premium'::text])))",
                        "u:customer:UNIQUE (email)");
    }

    private static String table(final String name) {
        return schema.schema() + "." + name;
    }

    private static List<String> names(final ResultSet result, final String column) throws SQLException {
        try (result) {
            final List<String> names = new ArrayList<>();
            while (result.next()) {
                names.add(result.getString(column));
            }
            return names;
        }
    }
}
