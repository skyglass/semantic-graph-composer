package net.skycomposer.moneytrail.gateway;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import net.skycomposer.moneytrail.Booking;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * A clerk books money to an account that another clerk closed meanwhile: the closed account is kept as a tombstone,
 * the gateway refuses the booking when it applies it, and no money moves (keep-a-deleted-aggregate-as-a-tombstone).
 */
@Tag("gateway-only")
@DisabledIfSystemProperty(named = MoneyTrailConnection.PROPERTY, matches = "database",
        disabledReason = "a case of the gateway's own behaviour (ADR-53)")
@SemanticGraphTest(schema = "money_trail_closed")
class MoneyTrailClosedAccountIT {
    @Test
    void refusesABookingOnAnAccountClosedMeanwhileAndMovesNoMoney(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        bank.open();
        bank.open("MT-01", 100);
        bank.open("MT-02", 0);
        final Booking stale = bank.booking("MT-01", "MT-02", 30);

        final SaveOutcome closed = bank.close("MT-02");
        bank.send(stale);
        final SaveOutcome refused = bank.outcome(stale);

        assertThat(closed).isEqualTo(SaveOutcome.APPLIED);
        assertThat(refused.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(refused.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-19");
        assertThat(bank.finds("MT-02")).isFalse();
        assertThat(bank.balance("MT-01")).isEqualByComparingTo(BigDecimal.valueOf(100));
        assertThat(bank.transfers()).doesNotContain(stale.transferId().toString());
    }
}
