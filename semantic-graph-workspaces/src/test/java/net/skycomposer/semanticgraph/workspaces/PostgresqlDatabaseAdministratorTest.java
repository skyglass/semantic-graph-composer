package net.skycomposer.semanticgraph.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

/** The statements the database administrator writes: every name quoted, every value bound, configured names plain. */
class PostgresqlDatabaseAdministratorTest {
    private final List<String> executed = new ArrayList<>();
    private final List<String> prepared = new ArrayList<>();
    private final List<List<Object>> bound = new ArrayList<>();
    private int connections;

    // [utest -> dsn~every-name-in-generated-sql-quoted-by-the-dialect~1]
    @Test
    void quotesEveryNameItWritesAndBindsEveryValue() {
        final PostgresqlDatabaseAdministrator administrator = new PostgresqlDatabaseAdministrator(database(),
                "sgc_apply", "workspace_logins");
        final WorkspaceName ada = new WorkspaceName("ada-lab");
        administrator.ensureRole(ada);
        administrator.ensureSchema(ada);
        administrator.ensureGrants(ada);
        assertThat(this.executed).containsExactly("CREATE ROLE \"workspace_logins\" NOLOGIN",
                "CREATE ROLE \"ws_ada_lab\" LOGIN IN ROLE \"workspace_logins\"",
                "CREATE SCHEMA IF NOT EXISTS \"ws_ada_lab\" AUTHORIZATION \"ws_ada_lab\"",
                "ALTER ROLE \"ws_ada_lab\" SET search_path = \"ws_ada_lab\"",
                "GRANT USAGE ON SCHEMA \"ws_ada_lab\" TO \"sgc_apply\"",
                "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA \"ws_ada_lab\" TO \"sgc_apply\"",
                "ALTER DEFAULT PRIVILEGES FOR ROLE \"ws_ada_lab\" IN SCHEMA \"ws_ada_lab\" GRANT SELECT, INSERT, "
                        + "UPDATE, DELETE ON TABLES TO \"sgc_apply\"",
                "REVOKE ALL ON SCHEMA public FROM \"ws_ada_lab\"", "GRANT \"workspace_logins\" TO \"ws_ada_lab\"",
                "ALTER ROLE \"ws_ada_lab\" LOGIN PASSWORD NULL");
        assertThat(this.prepared).allSatisfy(query -> assertThat(query).doesNotContain("'", "workspace_logins",
                "ws_ada_lab"));
        assertThat(this.bound).contains(List.of("workspace_logins"), List.of("ws_ada_lab"), List.of(
                "workspace_logins", "ws_ada_lab"));
    }

    // [utest -> dsn~every-name-in-generated-sql-quoted-by-the-dialect~1]
    @ParameterizedTest
    @ValueSource(strings = {"x; DROP SCHEMA ws_ada CASCADE", "Logins", "log\"ins", "9logins", ""})
    void refusesAConfiguredRoleNameThatIsNotPlainBeforeAnyStatement(final String name) {
        assertThatThrownBy(() -> new PostgresqlDatabaseAdministrator(database(), name, "workspace_logins"))
                .isInstanceOf(SemanticGraphException.class).hasMessageContaining("E-SGR-WSP-6")
                .hasMessageContaining("studio.database.apply-login");
        assertThatThrownBy(() -> new PostgresqlDatabaseAdministrator(database(), "sgc_apply", name))
                .isInstanceOf(SemanticGraphException.class).hasMessageContaining("E-SGR-WSP-6")
                .hasMessageContaining("studio.database.token-group");
        assertThat(this.connections).isZero();
    }

    @Test
    void refusesAMissingRoleName() {
        assertThatThrownBy(() -> new PostgresqlDatabaseAdministrator(database(), null, "workspace_logins"))
                .hasMessageContaining("E-SGR-WSP-6").hasMessageContaining("none");
    }

    /** A database that knows no role yet and records every statement. */
    private DataSource database() {
        return proxy(DataSource.class, (method, arguments) -> {
            if (!method.equals("getConnection")) {
                throw new UnsupportedOperationException(method);
            }
            this.connections++;
            return proxy(Connection.class, (call, parameters) -> switch (call) {
            case "createStatement" -> proxy(Statement.class, (statementCall, sql) -> {
                if (statementCall.equals("execute")) {
                    this.executed.add((String) sql[0]);
                    return false;
                }
                return null;
            });
            case "prepareStatement" -> {
                this.prepared.add((String) parameters[0]);
                final List<Object> values = new ArrayList<>();
                this.bound.add(values);
                yield proxy(PreparedStatement.class, (preparedCall, values2) -> switch (preparedCall) {
                case "setString" -> {
                    values.add(values2[1]);
                    yield null;
                }
                case "executeQuery" -> proxy(ResultSet.class, (resultCall, ignored) -> resultCall.equals("next")
                        ? Boolean.FALSE : null);
                default -> null;
                });
            }
            default -> null;
            });
        });
    }

    @FunctionalInterface
    private interface Answer {
        Object answer(String method, Object[] arguments) throws Exception;
    }

    private static <T> T proxy(final Class<T> type, final Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (instance, method,
                arguments) -> answer.answer(method.getName(), arguments == null ? new Object[0] : arguments)));
    }
}
