package net.skycomposer.moneytrail.gateway;

import java.util.List;
import java.util.UUID;

/**
 * A clerk of Money Trail who books transfers through the gateway and books again a transfer refused as stale
 * ({@code transfer-money}, {@code add-a-beneficial-owner}).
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
        throw new UnsupportedOperationException("Not built yet: a clerk who books again a stale transfer");
    }

    /** @return the bank the clerk books in */
    MoneyTrailBank bank() {
        return this.bank;
    }
}
