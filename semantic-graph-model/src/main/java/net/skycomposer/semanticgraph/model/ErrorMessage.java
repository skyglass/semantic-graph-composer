package net.skycomposer.semanticgraph.model;

/**
 * The text of every error of the semantic graph composer: an error code, what happened, and how to fix it. The codes are
 * {@code E-SGR-<module>-<n>}, with the modules of the developer guide ("Error codes").
 */
public final class ErrorMessage {
    private ErrorMessage() {
    }

    /**
     * @param code       the error code, such as {@code E-SGR-MOD-2}
     * @param message    what happened, naming the class, member, or statement
     * @param mitigation what to change
     * @return the error's text
     */
    public static String of(final String code, final String message, final String mitigation) {
        return code + ": " + message + " Mitigation: " + mitigation;
    }
}
