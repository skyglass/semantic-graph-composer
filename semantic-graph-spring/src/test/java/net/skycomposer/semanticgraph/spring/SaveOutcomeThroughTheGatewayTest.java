package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/** How the repositories read an outcome with {@code SHOW GATEWAY OUTCOME}, against a gateway that answers rows. */
class SaveOutcomeThroughTheGatewayTest {
    private final List<String> asked = new ArrayList<>();

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void mapsEveryStateOfTheGateway() {
        final Optional<List<Boolean>> mustChange = Optional.of(List.of(true, true));
        assertThat(SemanticGraphRepositories.outcomeOf("P:1:1", "buffered", null, null, null, mustChange))
                .isEqualTo(SaveOutcome.PENDING);
        assertThat(SemanticGraphRepositories.outcomeOf("P:1:1", "applied", "1,1", null, null, mustChange))
                .isEqualTo(SaveOutcome.APPLIED);
        assertThat(SemanticGraphRepositories.outcomeOf("P:1:1", "something new", null, null, null, mustChange))
                .isEqualTo(SaveOutcome.UNKNOWN);
        final SaveOutcome stale = SemanticGraphRepositories.outcomeOf("P:1:1", "dead letter", null, "SGR06",
                "W-SGC-97", mustChange);
        assertThat(stale.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(stale.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-7");
        assertThat(stale.refusal().orElseThrow().getMessage()).contains("P:1:1", "version guard");
        assertThat(SemanticGraphRepositories.outcomeOf("P:1:1", "dead letter", null, "23505", "W-SGC-97", mustChange)
                .refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-8");
    }

    @Test
    void reportsOnlyTheStatementsThatHadToChangeARowAndChangedNone() {
        final SaveOutcome lost = SemanticGraphRepositories.outcomeOf("P:1:1", "applied", "1,0,0", null, null,
                Optional.of(List.of(true, false, true)));

        assertThat(lost.state()).isEqualTo(SaveOutcome.State.UNCHANGED);
        assertThat(lost.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-13");
        assertThat(lost.refusal().orElseThrow().getMessage()).contains("statements [3] changed no row",
                "reversing booking");
        assertThat(SemanticGraphRepositories.outcomeOf("P:1:1", "applied", "1,0", null, null, Optional.empty()))
                .as("a transaction another process sent: nothing to compare").isEqualTo(SaveOutcome.APPLIED);
        assertThat(SemanticGraphRepositories.outcomeOf("P:1:1", "applied", null, null, null, Optional.of(List
                .of(true)))).as("applied before the gateway kept row counts").isEqualTo(SaveOutcome.APPLIED);
    }

    @Test
    void writesTheKeyAsALiteralAndTheWaitInMilliseconds() {
        assertThat(SemanticGraphRepositories.showOutcome("P:o'brien:1", Duration.ZERO))
                .isEqualTo("SHOW GATEWAY OUTCOME 'P:o''brien:1'");
        assertThat(SemanticGraphRepositories.showOutcome("P:1:1", Duration.ofSeconds(5)))
                .isEqualTo("SHOW GATEWAY OUTCOME 'P:1:1' WAIT '5000 ms'");
    }

    @Test
    void waitsLongerThanTheGatewaysLongestWaitInSteps() {
        final SemanticGraphRepositories repositories = repositories("jdbc:postgresql://gateway/db",
                List.of("buffered", "buffered", "buffered", "applied").iterator());

        assertThat(repositories.awaitOutcome("P:1:1", Duration.ofSeconds(30))).isEqualTo(SaveOutcome.APPLIED);
        assertThat(this.asked).hasSize(4).first().asString().doesNotContain("WAIT");
        assertThat(this.asked.subList(1, 4)).allSatisfy(statement -> assertThat(statement).endsWith(
                "WAIT '5000 ms'"));
    }

    @Test
    void endsPendingWhenItsOwnTimeoutPasses() {
        final SemanticGraphRepositories repositories = repositories("jdbc:postgresql://gateway/db",
                List.of("buffered", "buffered", "buffered", "buffered", "buffered", "buffered").iterator());

        assertThat(repositories.awaitOutcome("P:1:1", Duration.ZERO)).isEqualTo(SaveOutcome.PENDING);
        assertThat(this.asked).singleElement().asString().doesNotContain("WAIT");
    }

    @Test
    void answersAKeyTheGatewayDoesNotKnowAsUnknown() {
        assertThat(repositories("jdbc:postgresql://gateway/db", List.<String>of().iterator()).outcome("P:1:1"))
                .isEqualTo(SaveOutcome.UNKNOWN);
    }

    @Test
    void refusesToReadAnOutcomeOverTheGatewaysOwnDriver() {
        assertThatThrownBy(() -> repositories("jdbc:sgc://gateway/db", List.of("applied").iterator())
                .outcome("P:1:1")).isInstanceOfSatisfying(SemanticGraphException.class, refusal -> assertThat(
                        refusal.code()).isEqualTo("E-SGR-SPR-15")).hasMessageContaining("PostgreSQL protocol");
        assertThat(this.asked).isEmpty();
    }

    @Test
    void answersADeadLetterWhoseDeadlinePassedAsRefusedWithItsOwnCode() {
        final SaveOutcome late = SemanticGraphRepositories.outcomeOf("P:1:1", "dead letter", null, "57014",
                "W-SGC-139", Optional.empty());

        assertThat(late.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(late.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-17");
        assertThat(late.refusal().orElseThrow().getMessage()).contains("P:1:1", "deadline passed",
                "none of its writes took effect", "under a new key");
    }

    @Test
    void answersAWriteOfADeletedAggregateAsRefusedWithItsOwnCode() {
        final SaveOutcome deleted = SemanticGraphRepositories.outcomeOf("P:1:2", "dead letter", null, "SGR07",
                "W-SGC-97", Optional.empty());

        assertThat(deleted.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(deleted.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-19");
        assertThat(deleted.refusal().orElseThrow().getMessage()).contains("P:1:2", "was deleted meanwhile",
                "give a new aggregate a new identity");
    }

    @Test
    // [utest -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    void answersAChangeOfAnAppendOnlyAggregateAsRefusedWithItsOwnCode() {
        final SaveOutcome changed = SemanticGraphRepositories.outcomeOf("Receipt:r-1:own", "dead letter", null,
                "SGR08", "W-SGC-97", Optional.empty());

        assertThat(changed.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(changed.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-20");
        assertThat(changed.refusal().orElseThrow().getMessage()).contains("Receipt:r-1:own",
                "changed or deleted an append-only aggregate", "record a new aggregate that names the one it corrects");
    }

    @Test
    void sendsTheNextSaveUnderARetryKeyOnlyAfterARefusalWasRead() {
        final SemanticGraphRepositories repositories = repositories("jdbc:postgresql://gateway/db",
                List.of("dead letter", "applied", "dead letter").iterator());

        assertThat(repositories.keyToSend("P:1:1")).as("a first save, or a resend after a lost answer")
                .isEqualTo("P:1:1");
        assertThat(repositories.keyToSend("P:1:1")).isEqualTo("P:1:1");
        assertThat(repositories.outcome("P:1:1").state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(repositories.lastKey("P:1:1")).as("what was sent last").isEqualTo("P:1:1");
        assertThat(repositories.keyToSend("P:1:1")).isEqualTo("P:1:1:2");
        assertThat(repositories.lastKey("P:1:1")).isEqualTo("P:1:1:2");
        assertThat(repositories.outcome("P:1:1:2")).isEqualTo(SaveOutcome.APPLIED);
        assertThat(repositories.keyToSend("P:1:1")).as("a resend of the retry").isEqualTo("P:1:1:2");
        assertThat(repositories.outcome("P:1:1").state()).as("the refusal of an earlier attempt read again")
                .isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(repositories.keyToSend("P:1:1")).isEqualTo("P:1:1:2");
        assertThat(repositories.deadline(Duration.ofSeconds(2)).lastKey("P:1:1")).as("shared by every copy")
                .isEqualTo("P:1:1:2");
    }

    @Test
    void waitsForAnOutcomeUntilTheDeadlineAndTheGatewaysLongestWaitPassed() {
        final SemanticGraphRepositories repositories = repositories("jdbc:postgresql://gateway/db",
                List.of("buffered", "dead letter").iterator()).deadline(Duration.ofMillis(1));

        assertThat(repositories.deadline()).isEqualTo(Duration.ofMillis(1));
        assertThat(repositories.awaitOutcome("P:1:1").state()).isEqualTo(SaveOutcome.State.REFUSED);
        // The second ask waits what is left of the deadline (1 ms) and the 5 s of grace, at most the gateway's 5 s.
        assertThat(this.asked).hasSize(2).last().asString().matches(".* WAIT '(4[89]\\d\\d|5000) ms'");
        assertThat(repositories("jdbc:postgresql://gateway/db", List.<String>of().iterator()).deadline())
                .isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void refusesADeadlineShorterThanAMillisecond() {
        final SemanticGraphRepositories repositories = repositories("jdbc:postgresql://gateway/db",
                List.<String>of().iterator());

        assertThatThrownBy(() -> repositories.deadline(Duration.ZERO)).isInstanceOfSatisfying(
                SemanticGraphException.class, refusal -> assertThat(refusal.code()).isEqualTo("E-SGR-SPR-18"));
        assertThatThrownBy(() -> repositories.deadline(null)).isInstanceOf(SemanticGraphException.class);
    }

    /** Repositories on a gateway that answers each SHOW GATEWAY OUTCOME with the next state, or no row at the end. */
    private SemanticGraphRepositories repositories(final String url, final Iterator<String> states) {
        final DataSource dataSource = proxy(DataSource.class, (method, arguments) -> switch (method) {
        case "getConnection" -> connection(url, states);
        default -> null;
        });
        return new SemanticGraphRepositories(dataSource, SemanticModel.empty(), new PostgresqlDatabase(),
                Optional.empty());
    }

    private Connection connection(final String url, final Iterator<String> states) {
        final DatabaseMetaData metaData = proxy(DatabaseMetaData.class, (method, arguments) -> "getURL".equals(method)
                ? url : null);
        final Statement statement = proxy(Statement.class, (method, arguments) -> switch (method) {
        case "executeQuery" -> {
            this.asked.add((String) arguments[0]);
            yield rows(states.hasNext() ? List.of(Map.of("state", states.next())) : List.of());
        }
        default -> null;
        });
        return proxy(Connection.class, (method, arguments) -> switch (method) {
        case "getMetaData" -> metaData;
        case "getAutoCommit" -> true;
        case "createStatement" -> statement;
        default -> null;
        });
    }

    private static ResultSet rows(final List<Map<String, String>> rows) {
        final Iterator<Map<String, String>> next = rows.iterator();
        final List<Map<String, String>> current = new ArrayList<>();
        return proxy(ResultSet.class, (method, arguments) -> switch (method) {
        case "next" -> {
            current.clear();
            if (next.hasNext()) {
                current.add(next.next());
            }
            yield !current.isEmpty();
        }
        case "getString" -> current.getFirst().get((String) arguments[0]);
        default -> null;
        });
    }

    private interface Answer {
        Object answer(String method, Object[] arguments);
    }

    private static <T> T proxy(final Class<T> type, final Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, arguments) -> {
                    final Object value = answer.answer(method.getName(), arguments);
                    if (value == null && method.getReturnType() == boolean.class) {
                        return false;
                    }
                    return value;
                }));
    }
}
