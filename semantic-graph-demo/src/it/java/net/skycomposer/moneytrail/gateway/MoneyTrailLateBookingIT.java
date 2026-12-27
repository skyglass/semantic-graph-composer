package net.skycomposer.moneytrail.gateway;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import net.skycomposer.moneytrail.Booking;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * A clerk's booking that the gateway did not start to apply within its deadline is answered as refused and never lands
 * afterwards, so the clerk books it again (give-an-asynchronous-save-a-deadline).
 */
@Tag("gateway-only")
@DisabledIfSystemProperty(named = MoneyTrailConnection.PROPERTY, matches = "database",
        disabledReason = "a case of the gateway's own behaviour (ADR-53)")
@SemanticGraphTest(schema = "money_trail_late")
class MoneyTrailLateBookingIT {
    @Test
    void refusesABookingTheGatewayDidNotApplyByItsDeadlineAndTakesTheNextOne(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        bank.open();
        bank.open("MT-01", 100);
        bank.open("MT-02", 0);
        final Booking late = bank.booking("MT-01", "MT-02", 30);

        bank.send(late, Duration.ofMillis(1));
        final SaveOutcome refused = bank.outcome(late);
        final Booking again = bank.booking("MT-01", "MT-02", 30);
        bank.send(again);

        assertThat(refused.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(refused.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-17");
        assertThat(bank.outcome(again)).isEqualTo(SaveOutcome.APPLIED);
        assertThat(bank.balance("MT-01")).isEqualByComparingTo(BigDecimal.valueOf(70));
        assertThat(bank.balance("MT-02")).isEqualByComparingTo(BigDecimal.valueOf(30));
        assertThat(bank.transfers()).doesNotContain(late.transferId().toString())
                .contains(again.transferId().toString());
    }
}
