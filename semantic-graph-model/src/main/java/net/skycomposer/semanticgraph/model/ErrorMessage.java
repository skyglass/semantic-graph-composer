package net.skycomposer.semanticgraph.model;

import java.util.regex.Pattern;

/**
 * The text of every error and warning of the semantic graph composer: a code, what happened, and how to fix it. The
 * codes are {@code E-SGR-<module>-<n>} and {@code W-SGR-<module>-<n>}, with the modules of the developer guide ("Error
 * codes"). SGC is SQL Gateway Composer's prefix, never this library's (ADR-15).
 */
public final class ErrorMessage {
    private static final Pattern CODE = Pattern.compile("[EW]-SGR-[A-Z]{2,5}-[1-9][0-9]*");

    private ErrorMessage() {
    }

    /**
     * @param code       the code, such as {@code E-SGR-MOD-2}
     * @param message    what happened, naming the class, member, or statement
     * @param mitigation what to change
     * @return the message's text
     * @throws IllegalArgumentException when the code is not one of this library's, such as a gateway's {@code E-SGC-94}
     */
    // [impl -> dsn~errors-with-codes-and-mitigations~1]
    public static String of(final String code, final String message, final String mitigation) {
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("'" + code + "' is not a code of the semantic graph composer: use "
                    + "E-SGR-<module>-<n> or W-SGR-<module>-<n>; E-SGC and W-SGC are SQL Gateway Composer's (ADR-15).");
        }
        return code + ": " + message + " Mitigation: " + mitigation;
    }
}
