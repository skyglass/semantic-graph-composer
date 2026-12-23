package net.skycomposer.semanticgraph.workspaces;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * The database behind the gateway, as its administrator: PostgreSQL directly, since the gateway's logins have no right
 * to create roles and schemas (ADR-27). Each statement checks what exists first, so every step may run again.
 */
public final class PostgresqlDatabaseAdministrator implements DatabaseAdministrator {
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
        if (!tokenGroup.matches("[a-z_][a-z0-9_]*")) {
            throw new IllegalArgumentException("A token group is a plain lowercase role name.");
        }
        this.administrator = administrator;
        this.applyLogin = applyLogin;
        this.tokenGroup = tokenGroup;
    }

    @Override
    public void ensureRole(final WorkspaceName workspace) {
        if (!exists("SELECT 1 FROM pg_roles WHERE rolname = ?", this.tokenGroup)) {
            execute(workspace, "CREATE ROLE " + this.tokenGroup + " NOLOGIN");
        }
        if (!exists("SELECT 1 FROM pg_roles WHERE rolname = ?", workspace.schema())) {
            // A login without a password: only a token of the workspace's client lets it in, through the token group.
            execute(workspace, "CREATE ROLE " + workspace.schema() + " LOGIN IN ROLE " + this.tokenGroup);
        }
    }

    @Override
    public void ensureSchema(final WorkspaceName workspace) {
        execute(workspace, "CREATE SCHEMA IF NOT EXISTS " + workspace.schema() + " AUTHORIZATION " + workspace.schema());
    }

    @Override
    public void ensureGrants(final WorkspaceName workspace) {
        final String schema = workspace.schema();
        execute(workspace, "ALTER ROLE " + schema + " SET search_path = " + schema);
        execute(workspace, "GRANT USAGE ON SCHEMA " + schema + " TO " + this.applyLogin);
        execute(workspace, "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA " + schema + " TO "
                + this.applyLogin);
        execute(workspace, "ALTER DEFAULT PRIVILEGES FOR ROLE " + schema + " IN SCHEMA " + schema
                + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + this.applyLogin);
        // Every role may use the schema public of a database; a workspace keeps to its own schema.
        execute(workspace, "REVOKE ALL ON SCHEMA public FROM " + schema);
        if (!exists("SELECT 1 FROM pg_auth_members m JOIN pg_roles g ON g.oid = m.roleid JOIN pg_roles r "
                + "ON r.oid = m.member WHERE g.rolname = '" + this.tokenGroup + "' AND r.rolname = ?", schema)) {
            execute(workspace, "GRANT " + this.tokenGroup + " TO " + schema);
        }
        // A role of an earlier version had a password, or no login until it got one: a token is its only login now.
        execute(workspace, "ALTER ROLE " + schema + " LOGIN PASSWORD NULL");
    }

    private boolean exists(final String query, final String name) {
        try (Connection connection = this.administrator.getConnection();
                PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, name);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        } catch (final SQLException exception) {
            throw failed(name, exception);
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
