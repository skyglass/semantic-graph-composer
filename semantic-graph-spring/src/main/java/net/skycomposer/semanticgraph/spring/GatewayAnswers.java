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

    /** The gateway's warning code of a dead letter whose deadline passed before its apply started. */
    private static final String DEADLINE_PASSED = "W-SGC-139";
    /** Its SQLSTATE, query canceled. */
    private static final String DEADLINE_SQLSTATE = "57014";

    private GatewayAnswers() {
    }

    /**
     * @param sqlState  a dead letter's SQLSTATE
     * @param errorCode its warning code
     * @return whether the gateway kept it as a dead letter because its deadline passed before its apply started
     */
    static boolean deadlinePassed(final String sqlState, final String errorCode) {
        return DEADLINE_SQLSTATE.equals(sqlState) || DEADLINE_PASSED.equals(errorCode);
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
