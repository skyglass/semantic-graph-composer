package net.skycomposer.semanticgraph.model;

/** A refusal of the semantic graph composer; its message starts with its error code ({@link ErrorMessage}). */
public class SemanticGraphException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** @param message the error's text, built with {@link ErrorMessage} */
    public SemanticGraphException(final String message) {
        super(message);
    }

    /**
     * @param message the error's text, built with {@link ErrorMessage}
     * @param cause   the failure that caused it
     */
    public SemanticGraphException(final String message, final Throwable cause) {
        super(message, cause);
    }

    /** @return what the caller does next; none for a build error ({@link NextStep}) */
    public java.util.Optional<NextStep> nextStep() {
        return NextStep.of(code());
    }

    /** @return the error code at the start of the message */
    public String code() {
        final String message = getMessage();
        final int colon = message.indexOf(':');
        return colon < 0 ? "" : message.substring(0, colon);
    }
}
