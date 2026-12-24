package net.skycomposer.semanticgraph.workspaces;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDialect;

/**
 * The database behind the gateway, as its administrator: PostgreSQL directly, since the gateway's logins have no right
 * to create roles and schemas (ADR-27). Each statement checks what exists first, so every step may run again. Every
 * name it writes is quoted by PostgreSQL's dialect, and every value is bound (ADR-52).
 */
public final class PostgresqlDatabaseAdministrator implements DatabaseAdministrator {
    private static final PostgresqlDialect DIALECT = new PostgresqlDialect();
    private static final java.util.regex.Pattern PLAIN_ROLE = java.util.regex.Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    private final DataSource administrator;
    private final String applyLogin;
    private final String tokenGroup;

    /**
     * @param administrator the database as its administrator
     * @param applyLogin    the gateway's login that applies asynchronous writes, which gets the use of every workspace's
     *                      schema
     * @param tokenGroup    the group role whose members log in only with a token, as one line of the database's
     *                      {@code pg_hba.conf} names it, such as {@code workspace_logins}
     */
    public PostgresqlDatabaseAdministrator(final DataSource administrator, final String applyLogin,
            final String tokenGroup) {
        this.administrator = administrator;
        this.applyLogin = plain("studio.database.apply-login", applyLogin);
        this.tokenGroup = plain("studio.database.token-group", tokenGroup);
    }

    /**
     * A configured role name is a plain lowercase name, as the database's access configuration names it; it is quoted
     * anyway when it is written (ADR-52).
     */
    private static String plain(final String setting, final String name) {
        if (name == null || !PLAIN_ROLE.matcher(name).matches()) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-WSP-6", "The setting " + setting
                    + " is not a plain lowercase role name: " + (name == null ? "none" : "\"" + name + "\""),
                    "Name the role with lowercase letters, digits, and underscores, starting with a letter or an "
                            + "underscore, at most 63 characters, as the database's access configuration names it."));
        }
        return name;
    }

    // [impl -> dsn~every-name-in-generated-sql-quoted-by-the-dialect~1]
    private static String q(final String name) {
        return DIALECT.quote(name);
    }

    @Override
    public void ensureRole(final WorkspaceName workspace) {
        if (!exists("SELECT 1 FROM pg_roles WHERE rolname = ?", this.tokenGroup)) {
            execute(workspace, "CREATE ROLE " + q(this.tokenGroup) + " NOLOGIN");
        }
        if (!exists("SELECT 1 FROM pg_roles WHERE rolname = ?", workspace.schema())) {
            // A login without a password: only a token of the workspace's client lets it in, through the token group.
            execute(workspace, "CREATE ROLE " + q(workspace.schema()) + " LOGIN IN ROLE " + q(this.tokenGroup));
        }
    }

    @Override
    public void ensureSchema(final WorkspaceName workspace) {
        execute(workspace, "CREATE SCHEMA IF NOT EXISTS " + q(workspace.schema()) + " AUTHORIZATION "
                + q(workspace.schema()));
    }

    @Override
    public void ensureGrants(final WorkspaceName workspace) {
        final String schema = workspace.schema();
        execute(workspace, "ALTER ROLE " + q(schema) + " SET search_path = " + q(schema));
        execute(workspace, "GRANT USAGE ON SCHEMA " + q(schema) + " TO " + q(this.applyLogin));
        execute(workspace, "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA " + q(schema) + " TO "
                + q(this.applyLogin));
        execute(workspace, "ALTER DEFAULT PRIVILEGES FOR ROLE " + q(schema) + " IN SCHEMA " + q(schema)
                + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + q(this.applyLogin));
        // Every role may use the schema public of a database; a workspace keeps to its own schema.
        execute(workspace, "REVOKE ALL ON SCHEMA public FROM " + q(schema));
        if (!exists("SELECT 1 FROM pg_auth_members m JOIN pg_roles g ON g.oid = m.roleid JOIN pg_roles r "
                + "ON r.oid = m.member WHERE g.rolname = ? AND r.rolname = ?", this.tokenGroup, schema)) {
            execute(workspace, "GRANT " + q(this.tokenGroup) + " TO " + q(schema));
        }
        // A role of an earlier version had a password, or no login until it got one: a token is its only login now.
        execute(workspace, "ALTER ROLE " + q(schema) + " LOGIN PASSWORD NULL");
    }

    private boolean exists(final String query, final String... names) {
        try (Connection connection = this.administrator.getConnection();
                PreparedStatement statement = connection.prepareStatement(query)) {
            for (int index = 0; index < names.length; index++) {
                statement.setString(index + 1, names[index]);
            }
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        } catch (final SQLException exception) {
            throw failed(names[names.length - 1], exception);
        }
    }

    private void execute(final WorkspaceName workspace, final String sql) {
        try (Connection connection = this.administrator.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (final SQLException exception) {
            throw failed(workspace.schema(), exception);
        }
    }

    private static SemanticGraphException failed(final String schema, final SQLException exception) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-WSP-2", "The database administrator could not "
                + "provision the schema and role " + schema + ": " + exception.getMessage(), "Check that the "
                + "administrator's login may create roles and schemas, then run the provisioner again; it finishes "
                + "what it started."), exception);
    }
}
