package net.skycomposer.moneytrail.gateway;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.skycomposer.moneytrail.Booking;
import net.skycomposer.semanticgraph.spring.SaveOutcome;

/**
 * A clerk of Money Trail who books transfers through the gateway and books again a transfer refused as stale
 * ({@code transfer-money}), or opens accounts ({@code add-a-beneficial-owner}).
 */
final class Clerk {
    private final MoneyTrailBank bank;

    /** @param bank the bank the clerk books in, with its own sessions */
    Clerk(final MoneyTrailBank bank) {
        this.bank = bank;
    }

    /**
     * @param count  the number of transfers
     * @param source the paying account
     * @param target the receiving account
     * @param amount the money of each transfer
     * @return the identities of the transfers the gateway applied, each once
     */
    List<UUID> book(final int count, final String source, final String target, final int amount) {
        final List<UUID> applied = new ArrayList<>();
        while (applied.size() < count) {
            final Booking booking = this.bank.booking(source, target, amount);
            try {
                this.bank.send(booking);
            } catch (final SemanticGraphException refused) {
                // On the database's own driver a stale booking is refused at its save (ADR-53): book again.
                if (!"E-SGR-SPR-2".equals(refused.code())) {
                    throw refused;
                }
                continue;
            }
            final SaveOutcome outcome = this.bank.outcome(booking);
            if (outcome.equals(SaveOutcome.APPLIED)) {
                applied.add(booking.transferId());
            } else if (outcome.state() != SaveOutcome.State.REFUSED
                    || !"E-SGR-SPR-7".equals(outcome.refusal().orElseThrow().code())) {
                throw new IllegalStateException("The booking " + booking.transferId() + " ended " + outcome);
            }
            // Refused as stale: the accounts changed meanwhile, so the clerk reads them again and books again.
        }
        return applied;
    }

    /**
     * Opens personal accounts without money, as a clerk of version 1 does.
     *
     * @param count  the number of accounts
     * @param prefix the start of their account numbers, unique to the clerk
     * @return the numbers of the accounts opened
     */
    List<String> open(final int count, final String prefix) {
        final List<String> opened = new ArrayList<>();
        for (int account = 1; account <= count; account++) {
            final String number = prefix + account;
            this.bank.open(number, 0);
            opened.add(number);
        }
        return opened;
    }

    /** @return the bank the clerk books in */
    MoneyTrailBank bank() {
        return this.bank;
    }
}
