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
 * Two instances of Money Trail book against the same version of an account through a real gateway: one booking is
 * applied, the other is refused whole when the gateway applies it, and succeeds after reading the accounts again
 * ({@code answer-a-conflicting-asynchronous-save}, ADR-36).
 */
@Tag("gateway-only")
@DisabledIfSystemProperty(named = MoneyTrailConnection.PROPERTY, matches = "database",
        disabledReason = "a case of the gateway's own behaviour (ADR-53)")
@SemanticGraphTest(schema = "money_trail_conflict")
class MoneyTrailConflictingBookingIT {
    @Test
    void refusesTheStaleBookingWholeAndTakesItAfterReadingTheAccountsAgain(final TestSchema schema) {
        final MoneyTrailBank first = new MoneyTrailBank(schema);
        final MoneyTrailBank second = new MoneyTrailBank(schema);
        first.open();
        second.open();
        first.open("MT-01", 100);
        first.open("MT-02", 0);
        final Booking applied = first.booking("MT-01", "MT-02", 30);
        final Booking stale = second.booking("MT-01", "MT-02", 50);

        first.send(applied);
        assertThat(first.outcome(applied)).isEqualTo(SaveOutcome.APPLIED);
        second.send(stale);
        final SaveOutcome refused = second.outcome(stale);
        final Booking again = second.booking("MT-01", "MT-02", 50);
        second.send(again);

        assertThat(refused.state()).isEqualTo(SaveOutcome.State.REFUSED);
        assertThat(refused.refusal().orElseThrow().code()).isEqualTo("E-SGR-SPR-7");
        // SHOW GATEWAY OUTCOME answers the guard's own SQLSTATE, not the database's message naming the account.
        assertThat(refused.refusal().orElseThrow().getMessage()).contains("version guard");
        assertThat(second.outcome(again)).isEqualTo(SaveOutcome.APPLIED);
        assertThat(first.balance("MT-01")).isEqualByComparingTo(BigDecimal.valueOf(20));
        assertThat(first.balance("MT-02")).isEqualByComparingTo(BigDecimal.valueOf(80));
        assertThat(first.transfers()).doesNotContain(stale.transferId().toString())
                .contains(applied.transferId().toString(), again.transferId().toString());
    }
}
