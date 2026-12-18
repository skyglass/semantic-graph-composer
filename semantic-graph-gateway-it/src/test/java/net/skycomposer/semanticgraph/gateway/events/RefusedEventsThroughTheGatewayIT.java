package net.skycomposer.semanticgraph.gateway.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The repository refuses to record an event its aggregate cannot have or that has no recording time, before the
 * gateway gets the change, so neither the change nor the event is stored.
 */
@SemanticGraphTest(schema = "refused_events")
class RefusedEventsThroughTheGatewayIT {
    private static SemanticGraphRepository<Transfer, String> transfers;

    @BeforeAll
    static void createMoneyTrail(final TestSchema schema) {
        new SemanticGraphTemplate(new JdbcTemplate(schema.postgresqlDataSource()), new SemanticGraphTranslator(
                EventModels.moneyTrail(), new PostgresqlDatabase(), Optional.of(schema.schema()), schema.graph()))
                .createRelationalSchema();
        transfers = new SemanticGraphRepositories(schema.postgresqlDataSource(), EventModels.moneyTrail(),
                new PostgresqlDatabase(), Optional.of(schema.schema()), Account.class, Transfer.class)
                .guardVersions().repository(Transfer.class);
    }

    // [itest -> dsn~events-recorded-with-their-change~1]
    @Test
    void refusesAnEventOfAnotherAggregate() {
        final Transfer transfer = new Transfer("t-other", "MT-01", "MT-02", 5, Instant.EPOCH);
        transfer.registerEvent(new AccountClosed("MT-01", Instant.EPOCH));

        final SemanticGraphException refused = catchThrowableOfType(SemanticGraphException.class,
                () -> transfers.save(transfer));

        assertThat(refused.code()).isEqualTo("E-SGR-SPR-10");
        assertThat(refused.getMessage()).contains("AccountClosed", "no domain event of the Transfer");
        assertThat(transfer.version).isZero();
        assertThat(transfer.events).hasSize(1);
    }

    // [itest -> dsn~events-recorded-with-their-change~1]
    @Test
    void refusesAnEventWithoutARecordingTime() {
        final Transfer transfer = new Transfer("t-untimed", "MT-01", "MT-02", 5, Instant.EPOCH);
        transfer.registerEvent(new MoneyTransferred("t-untimed", "MT-01", "MT-02", transfer.amount, null));

        final SemanticGraphException refused = catchThrowableOfType(SemanticGraphException.class,
                () -> transfers.save(transfer));

        assertThat(refused.code()).isEqualTo("E-SGR-SPR-11");
        assertThat(refused.getMessage()).contains("MoneyTransferred", "no recording time");
        assertThat(transfer.version).isZero();
    }
}
