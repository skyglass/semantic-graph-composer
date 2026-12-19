package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.support.TransactionTemplate;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/**
 * A synchronous save whose commit loses its connection or is cancelled may still be applied by the gateway, so its
 * outcome is unknown ({@code E-SGR-SPR-16}), whether the repository or the application's transaction commits; and the
 * deadline of an asynchronous transaction is written on its first, keyed marker only (give-an-asynchronous-save-a-deadline).
 */
class SynchronousSaveWithAnUnknownOutcomeTest {
    private final List<String> prepared = new ArrayList<>();

    /** A synchronous aggregate without a version. */
    static final class Note {
        @Identity
        String noteId;
        @net.skycomposer.semanticgraph.annotation.Attribute
        String text;

        Note() {
        }

        Note(final String noteId, final String text) {
            this.noteId = noteId;
            this.text = text;
        }
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void reportsASaveWhoseCommitLostTheConnectionAsUnknown() {
        final SemanticGraphRepositories repositories = repositories(new SQLException("An I/O error occurred",
                "08006"));

        assertThatThrownBy(() -> repositories.repository(Note.class).save(new Note("n-1", "hello")))
                .isInstanceOfSatisfying(SemanticGraphException.class, unknown -> {
                    assertThat(unknown.code()).isEqualTo("E-SGR-SPR-16");
                    assertThat(unknown.getMessage()).contains("Note n-1 at version 1", "the connection was lost",
                            "may still apply it", "Find the aggregate again", "never send the same save again");
                });
    }

    @Test
    void reportsACommitTheApplicationsTransactionLostAsUnknown() {
        final DataSource dataSource = dataSource(new SQLException("canceling statement due to user request",
                "57014"));
        final SemanticGraphRepositories repositories = repositories(dataSource);

        assertThatThrownBy(() -> new TransactionTemplate(new SemanticGraphTransactionManager(dataSource))
                .executeWithoutResult(status -> repositories.repository(Note.class).save(new Note("n-2", "hi"))))
                .isInstanceOfSatisfying(SemanticGraphException.class, unknown -> {
                    assertThat(unknown.code()).isEqualTo("E-SGR-SPR-16");
                    assertThat(unknown.getMessage()).contains("Note n-2 at version 1", "the commit was cancelled");
                });
    }

    @Test
    void reportsAKnownFailureAsBefore() {
        assertThatThrownBy(() -> repositories(new SQLException("duplicate key", "23505")).repository(Note.class)
                .save(new Note("n-3", "x"))).isInstanceOfSatisfying(SemanticGraphException.class,
                        failure -> assertThat(failure.code()).isEqualTo("E-SGR-SPR-5"));
        assertThat(SemanticGraphRepositories.unknownOutcome(new SQLException("timeout", "57014"), false, "Note n"))
                .as("a cancelled statement before the commit rolls the transaction back").isEmpty();
        final DataSource dataSource = dataSource(new SQLException("connection lost", "08006"));
        assertThatThrownBy(() -> new TransactionTemplate(new SemanticGraphTransactionManager(dataSource))
                .executeWithoutResult(status -> {
                })).as("a transaction that saved no aggregate").isInstanceOf(DataAccessException.class);
    }

    // [utest -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    @Test
    void writesTheDeadlineOnTheFirstKeyedMarkerOnly() {
        final SemanticGraphRepository.Marking marking = new SemanticGraphRepository.Marking(Optional.of("P:1:1"),
                new ArrayList<>(), java.util.Set.of(), Optional.of(Duration.ofSeconds(30)));

        assertThat(marking.next("INSERT 1")).isEqualTo("/* sgc: async key='P:1:1' deadline='30000 ms' */ INSERT 1");
        assertThat(marking.next("UPDATE 2")).isEqualTo("/* sgc: async */ UPDATE 2");
        assertThat(new SemanticGraphRepository.Marking(Optional.empty(), new ArrayList<>(), java.util.Set.of(),
                Optional.of(Duration.ofSeconds(30))).next("INSERT 3")).as("a later save of the transaction")
                .isEqualTo("/* sgc: async */ INSERT 3");
    }

    private SemanticGraphRepositories repositories(final SQLException atCommit) {
        return repositories(dataSource(atCommit));
    }

    private static SemanticGraphRepositories repositories(final DataSource dataSource) {
        final SemanticModel model = new SemanticModel("urn:x#", "x", List.of(new Concept("Note", Note.class.getName(),
                ConceptKind.AGGREGATE, "", "", List.of(), new Attribute("noteId", Datatype.TEXT, true), List.of(
                        new Attribute("text", Datatype.TEXT, false)), List.of(), List.of(), false)), List.of());
        return new SemanticGraphRepositories(dataSource, model, new PostgresqlDatabase(), Optional.empty(),
                Note.class);
    }

    private DataSource dataSource(final SQLException atCommit) {
        final boolean[] autoCommit = { true };
        final PreparedStatement statement = proxy(PreparedStatement.class, (method, arguments) -> switch (method) {
        case "executeUpdate" -> 1;
        default -> null;
        });
        final Connection connection = proxy(Connection.class, (method, arguments) -> switch (method) {
        case "prepareStatement" -> {
            this.prepared.add((String) arguments[0]);
            yield statement;
        }
        case "getAutoCommit" -> autoCommit[0];
        case "setAutoCommit" -> {
            autoCommit[0] = (Boolean) arguments[0];
            yield null;
        }
        case "commit" -> throw atCommit;
        case "rollback" -> throw new SQLException("This connection has been closed.", "08003");
        default -> null;
        });
        return proxy(DataSource.class, (method, arguments) -> "getConnection".equals(method) ? connection : null);
    }

    private interface Answer {
        Object answer(String method, Object[] arguments) throws SQLException;
    }

    private static <T> T proxy(final Class<T> type, final Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, arguments) -> {
                    final Object value = answer.answer(method.getName(), arguments);
                    if (value != null || !method.getReturnType().isPrimitive()
                            || method.getReturnType() == void.class) {
                        return value;
                    }
                    return method.getReturnType() == boolean.class ? (Object) false : (Object) 0;
                }));
    }
}
