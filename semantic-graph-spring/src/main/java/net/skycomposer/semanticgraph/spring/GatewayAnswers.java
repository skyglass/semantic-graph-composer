package net.skycomposer.semanticgraph.spring;

import java.sql.SQLException;

/**
 * The answers of SQL Gateway Composer that the library reads and translates into its own errors: the only place of the
 * library's production code that names a code of the gateway (ADR-15, {@code GatewayCodesArchitectureTest}). It only
 * recognizes them; it never builds an error message with one.
 */
final class GatewayAnswers {
    /** The gateway's refusal of a different transaction under an idempotency key it already holds. */
    private static final String DIFFERENT_RESEND = "E-SGC-131";
    /** Its SQLSTATE, invalid parameter value. */
    private static final String KEY_IN_USE = "22023";

    private GatewayAnswers() {
    }

    /**
     * @param exception one exception of a chain
     * @return whether it is the gateway's refusal of a different transaction under a used idempotency key
     */
    static boolean differentTransactionUnderAUsedKey(final SQLException exception) {
        return KEY_IN_USE.equals(exception.getSQLState()) && exception.getMessage() != null
                && exception.getMessage().contains(DIFFERENT_RESEND);
    }
}
