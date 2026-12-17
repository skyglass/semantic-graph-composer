package net.skycomposer.semanticgraph.model.change;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The version of a semantic model, {@code <major>.<minor>}: computed by the build, never written by the developer
 * (ADR-23). A change that removes something makes a new major version, any other change a new minor version.
 *
 * @param major the major version, from 1
 * @param minor the minor version, from 0
 */
public record ModelVersion(int major, int minor) implements Comparable<ModelVersion> {
    /** The version of the first released model. */
    public static final ModelVersion FIRST = new ModelVersion(1, 0);

    private static final Pattern TEXT = Pattern.compile("([1-9][0-9]*)\\.(0|[1-9][0-9]*)");

    /** Checks the version. */
    public ModelVersion {
        if (major < 1 || minor < 0) {
            throw new IllegalArgumentException("A model version is <major>.<minor>, from 1.0, not " + major + "."
                    + minor + ".");
        }
    }

    /**
     * @param text a version such as {@code 2.1}
     * @return the version
     */
    public static ModelVersion parse(final String text) {
        final Matcher matcher = TEXT.matcher(text);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("'" + text + "' is no model version such as 2.1.");
        }
        return new ModelVersion(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
    }

    /**
     * @param kind the kind of the change
     * @return the version after a change of that kind
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    public ModelVersion next(final ChangeKind kind) {
        return switch (kind) {
            case UNCHANGED -> this;
            case COMPATIBLE -> new ModelVersion(this.major, this.minor + 1);
            case BREAKING -> new ModelVersion(this.major + 1, 0);
        };
    }

    @Override
    public int compareTo(final ModelVersion other) {
        return this.major != other.major ? Integer.compare(this.major, other.major)
                : Integer.compare(this.minor, other.minor);
    }

    @Override
    public String toString() {
        return this.major + "." + this.minor;
    }
}
