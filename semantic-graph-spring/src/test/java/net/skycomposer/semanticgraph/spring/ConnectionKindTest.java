package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/** The probe that tells the gateway from the database, on stand-in connections (ADR-53). */
// [utest -> dsn~the-databases-own-driver-as-a-second-connection~1]
class ConnectionKindTest {
    /** What a stand-in connection did: the statements it ran and whether it rolled back. */
    private final List<String> calls = new ArrayList<>();

    @ParameterizedTest
    @CsvSource({ "jdbc:postgresql://db/app, 42601, false, DATABASE",
            "jdbc:postgresql://db/app, 42601, true, DATABASE",
            "jdbc:postgresql://gateway/app, , true, GATEWAY",
            "jdbc:postgresql://gateway/app, 42501, true, GATEWAY" })
    void tellsTheConnectionByOneProbe(final String url, final String refusal, final boolean autoCommit,
            final ConnectionKind expected) {
        assertThat(ConnectionKind.of(standIn(url, refusal, autoCommit))).isEqualTo(expected);
        assertThat(this.calls).first().isEqualTo(ConnectionKind.PROBE);
        assertThat(this.calls.contains("rollback")).isEqualTo(refusal != null && !autoCommit);
    }

    @Test
    void takesAnSgcUrlForTheGatewayWithoutAProbe() {
        assertThat(ConnectionKind.of(standIn("jdbc:sgc://gateway/app", "42601", true))).isEqualTo(
                ConnectionKind.GATEWAY);
        assertThat(this.calls).isEmpty();
    }

    @Test
    void refusesAConfiguredConnectionThatDisagrees() {
        assertThatThrownBy(() -> ConnectionKind.of(standIn("jdbc:postgresql://db/app", "42601", true), "gateway"))
                .isInstanceOfSatisfying(SemanticGraphException.class, refused -> assertThat(refused.code())
                        .isEqualTo("E-SGR-SPR-28"))
                .hasMessageContaining("\"gateway\"").hasMessageContaining("reaches the database");
    }

    @Test
    void takesAConfiguredConnectionThatAgrees() {
        assertThat(ConnectionKind.of(standIn("jdbc:postgresql://db/app", "42601", true), " database "))
                .isEqualTo(ConnectionKind.DATABASE);
    }

    @Test
    void refusesASettingThatIsNoConnection() {
        assertThatThrownBy(() -> ConnectionKind.of(standIn("jdbc:postgresql://db/app", "42601", true), "replica"))
                .isInstanceOfSatisfying(SemanticGraphException.class, refused -> assertThat(refused.code())
                        .isEqualTo("E-SGR-SPR-29"));
        assertThat(this.calls).isEmpty();
    }

    @Test
    void refusesADataSourceThatGivesNoConnection() {
        final DataSource unreachable = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> {
                    throw new SQLException("refused", "08001");
                });
        assertThatThrownBy(() -> ConnectionKind.of(unreachable)).isInstanceOfSatisfying(SemanticGraphException.class,
                refused -> assertThat(refused.code()).isEqualTo("E-SGR-SPR-30")).hasMessageContaining("08001");
    }

    @Test
    void keepsTheRepositoriesOnTheGatewayWithoutAWarning() {
        final SemanticGraphRepositories repositories = new SemanticGraphRepositories(standIn(
                "jdbc:sgc://gateway/app", null, true), new SemanticModel("urn:x#", "x", List.of(), List.of()),
                new PostgresqlDatabase(), Optional.empty()).connection("");
        assertThat(repositories.connectionKind()).isEqualTo(ConnectionKind.GATEWAY);
        assertThat(repositories.warnings()).isEmpty();
    }

    @Test
    void namesTheConnectionInItsSetting() {
        assertThat(ConnectionKind.GATEWAY.setting()).isEqualTo("gateway");
        assertThat(ConnectionKind.DATABASE.setting()).isEqualTo("database");
    }

    /**
     * @param url        the connection's URL
     * @param refusal    the SQLSTATE the probe is refused with; null when it is answered
     * @param autoCommit whether the connection commits each statement
     */
    private DataSource standIn(final String url, final String refusal, final boolean autoCommit) {
        final DatabaseMetaData metaData = proxy(DatabaseMetaData.class, (method, arguments) -> "getURL".equals(
                method) ? url : null);
        final Statement statement = proxy(Statement.class, (method, arguments) -> {
            if ("execute".equals(method)) {
                this.calls.add((String) arguments[0]);
                if (refusal != null) {
                    throw new SQLException("refused", refusal);
                }
                return true;
            }
            return null;
        });
        final Connection connection = proxy(Connection.class, (method, arguments) -> switch (method) {
            case "getMetaData" -> metaData;
            case "createStatement" -> statement;
            case "getAutoCommit" -> autoCommit;
            case "rollback" -> {
                this.calls.add("rollback");
                yield null;
            }
            default -> null;
        });
        return proxy(DataSource.class, (method, arguments) -> "getConnection".equals(method) ? connection : null);
    }

    private interface Answer {
        Object answer(String method, Object[] arguments) throws Throwable;
    }

    private static <T> T proxy(final Class<T> type, final Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, arguments) -> answer.answer(method.getName(), arguments)));
    }
}
