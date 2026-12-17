package net.skycomposer.semanticgraph.maven;

import java.util.List;

/** The compiled semantic model cannot be released: every refused change and every released file that disagrees. */
public final class ModelReleaseException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** The problems, each an error message with its mitigation. */
    private final transient List<String> problems;

    /** @param problems the problems, each an {@code E-SGR-MIG} message */
    public ModelReleaseException(final List<String> problems) {
        super(String.join("\n", problems));
        this.problems = List.copyOf(problems);
    }

    /** @return the problems, each an {@code E-SGR-MIG} message */
    public List<String> problems() {
        return this.problems;
    }
}
