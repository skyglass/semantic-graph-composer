package net.skycomposer.semanticgraph.model;

import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a caller does after an error of the library that it raised while the application ran: every run-time code has
 * exactly one next step, a build error none. Only a read or a write under its idempotency key is retried; an unknown
 * outcome, a conflict, and a database error the library does not know are found again.
 */
public enum NextStep {
    /** Send the same call again: a read, or a write under its idempotency key. */
    RETRY,
    /** Find the aggregate again and apply the change to what is stored. */
    FIND_AGAIN,
    /** Change the call or its data. */
    FIX_INPUT,
    /** An operator fixes the deployment: its migrations, its logins, or its configuration. */
    FIX_DEPLOYMENT;

    /** The next step of every code the library raises while the application runs. */
    private static final Map<String, NextStep> CODES = Map.ofEntries(
            Map.entry("E-SGR-HIB-1", FIX_DEPLOYMENT),
            Map.entry("E-SGR-HIB-2", FIX_INPUT),
            Map.entry("E-SGR-SPR-1", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-2", FIND_AGAIN),
            Map.entry("E-SGR-SPR-3", FIX_INPUT),
            Map.entry("E-SGR-SPR-4", FIX_INPUT),
            Map.entry("E-SGR-SPR-5", RETRY),
            Map.entry("E-SGR-SPR-6", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-7", FIND_AGAIN),
            Map.entry("E-SGR-SPR-8", FIND_AGAIN),
            Map.entry("E-SGR-SPR-9", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-10", FIX_INPUT),
            Map.entry("E-SGR-SPR-11", FIX_INPUT),
            Map.entry("E-SGR-SPR-12", FIND_AGAIN),
            Map.entry("E-SGR-SPR-13", FIND_AGAIN),
            Map.entry("E-SGR-SPR-14", FIX_INPUT),
            Map.entry("E-SGR-SPR-15", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-16", FIND_AGAIN),
            Map.entry("E-SGR-SPR-17", FIND_AGAIN),
            Map.entry("E-SGR-SPR-18", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-19", FIND_AGAIN),
            Map.entry("E-SGR-SPR-20", FIX_INPUT),
            Map.entry("E-SGR-SPR-21", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-22", FIX_INPUT),
            Map.entry("E-SGR-SPR-23", FIX_INPUT),
            Map.entry("E-SGR-WSP-1", FIX_INPUT),
            Map.entry("E-SGR-WSP-2", FIX_DEPLOYMENT),
            Map.entry("E-SGR-WSP-3", FIX_DEPLOYMENT),
            Map.entry("E-SGR-WSP-4", FIX_INPUT),
            Map.entry("E-SGR-WSP-5", FIX_DEPLOYMENT),
            Map.entry("E-SGR-WSP-6", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-24", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-25", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-26", RETRY),
            Map.entry("E-SGR-SPR-27", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-28", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-29", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-30", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-31", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-32", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SPR-33", FIX_INPUT),
            Map.entry("E-SGR-SPR-34", FIX_INPUT),
            Map.entry("E-SGR-SPR-35", FIX_INPUT),
            Map.entry("E-SGR-SQL-10", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SQL-11", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SQL-12", FIX_DEPLOYMENT),
            Map.entry("E-SGR-SQL-6", FIND_AGAIN),
            Map.entry("E-SGR-SQL-7", FIND_AGAIN),
            Map.entry("E-SGR-SQL-9", FIX_INPUT),
            Map.entry("E-SGR-TRN-1", FIX_INPUT),
            Map.entry("E-SGR-TRN-2", FIX_INPUT),
            Map.entry("E-SGR-TRN-3", FIX_INPUT),
            Map.entry("E-SGR-TRN-4", FIX_INPUT),
            Map.entry("E-SGR-TRN-6", FIX_INPUT),
            Map.entry("E-SGR-TRN-7", FIX_INPUT),
            Map.entry("E-SGR-TRN-8", FIX_INPUT),
            Map.entry("E-SGR-TRN-9", FIX_INPUT),
            Map.entry("E-SGR-TRN-10", FIX_INPUT),
            Map.entry("E-SGR-TRN-11", FIX_INPUT),
            Map.entry("E-SGR-TRN-12", FIX_DEPLOYMENT),
            Map.entry("E-SGR-TRN-13", FIX_INPUT),
            Map.entry("E-SGR-TRN-14", FIX_INPUT),
            Map.entry("E-SGR-TRN-15", FIX_INPUT),
            Map.entry("E-SGR-SQL-13", FIX_DEPLOYMENT));

    /** The SQLSTATEs of the library's own triggers: the version guard and the append-only guard. */
    private static final Map<String, NextStep> SQL_STATES = Map.of("SGR06", FIND_AGAIN, "SGR07", FIND_AGAIN, "SGR09",
            FIX_INPUT);

    private static final Pattern CODE = Pattern.compile("E-SGR-[A-Z]{2,5}-[1-9][0-9]*");

    /**
     * @param code an error code, such as {@code E-SGR-SPR-2}
     * @return its next step; none for a build error or a code the library does not raise while the application runs
     */
    public static Optional<NextStep> of(final String code) {
        return Optional.ofNullable(CODES.get(code));
    }

    /**
     * Reads the first error of the chain the library knows: its own exception, the SQLSTATE of its triggers, or any
     * other database error, which is found again, since whether it took effect is not known.
     *
     * @param failure an error, as the caller caught it, such as Spring's {@code DataAccessException}
     * @return its next step; none for an error that is neither the library's nor the database's
     */
    // [impl -> dsn~errors-with-codes-and-mitigations~1]
    public static Optional<NextStep> of(final Throwable failure) {
        Optional<NextStep> database = Optional.empty();
        for (Throwable cause = failure; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof final SemanticGraphException refusal) {
                return of(refusal.code());
            }
            if (cause instanceof final SQLException sql && database.isEmpty()) {
                database = Optional.of(Optional.ofNullable(SQL_STATES.get(sql.getSQLState()))
                        .or(() -> codeIn(sql.getMessage())).orElse(FIND_AGAIN));
            }
        }
        return database;
    }

    private static Optional<NextStep> codeIn(final String message) {
        if (message == null) {
            return Optional.empty();
        }
        final Matcher matcher = CODE.matcher(message);
        return matcher.find() ? of(matcher.group()) : Optional.empty();
    }
}
