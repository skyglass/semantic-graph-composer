package net.skycomposer.semanticgraph.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares generated text, such as DDL, Cypher, or OWL, with its reviewed golden file (ADR-32), and reports a change as
 * a line difference: {@code -} for the golden file's line, {@code +} for the generated one. With
 * {@code -Dgolden.update=true} it writes the generated text to the golden file instead, for review in the diff of the
 * change.
 */
public final class GoldenFile {
    /** The system property that writes the golden files instead of comparing them. */
    public static final String UPDATE = "golden.update";

    private static final int CONTEXT = 2;

    private GoldenFile() {
    }

    /**
     * @param golden    the golden file
     * @param generated the generated text
     * @throws AssertionError when the text differs from the golden file, or the golden file is missing
     */
    public static void assertMatches(final Path golden, final String generated) {
        assertMatches(golden, generated, Boolean.getBoolean(UPDATE));
    }

    static void assertMatches(final Path golden, final String generated, final boolean update) {
        final String actual = normalized(generated);
        try {
            if (update) {
                Files.createDirectories(golden.toAbsolutePath().getParent());
                Files.writeString(golden, actual);
                return;
            }
            if (!Files.isRegularFile(golden)) {
                throw new AssertionError("The golden file " + golden + " is missing. Write it with -D" + UPDATE
                        + "=true, and review it.");
            }
            final String expected = normalized(Files.readString(golden));
            if (!expected.equals(actual)) {
                throw new AssertionError("The generated text differs from its golden file " + golden
                        + " (- golden, + generated):\n" + difference(expected, actual) + "When the change is intended,"
                        + " write the golden file with -D" + UPDATE + "=true, and review its difference.");
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param expected the golden text
     * @param actual   the generated text
     * @return the changed lines with two lines of context: a golden line ({@code -}) or an unchanged one with its number
     *         in the golden file, a generated line ({@code +}) with its number in the generated text
     */
    static String difference(final String expected, final String actual) {
        final String[] a = expected.split("\n");
        final String[] b = actual.split("\n");
        final int[][] common = new int[a.length + 1][b.length + 1];
        for (int i = a.length - 1; i >= 0; i--) {
            for (int j = b.length - 1; j >= 0; j--) {
                common[i][j] = a[i].equals(b[j]) ? common[i + 1][j + 1] + 1
                        : Math.max(common[i + 1][j], common[i][j + 1]);
            }
        }
        final List<String> lines = new ArrayList<>();
        final List<Boolean> changed = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < a.length || j < b.length) {
            if (i < a.length && j < b.length && a[i].equals(b[j])) {
                lines.add(String.format("%4d   %s", i + 1, a[i]));
                changed.add(false);
                i++;
                j++;
            } else if (i < a.length && (j == b.length || common[i + 1][j] >= common[i][j + 1])) {
                lines.add(String.format("%4d - %s", i + 1, a[i]));
                changed.add(true);
                i++;
            } else {
                lines.add(String.format("%4d + %s", j + 1, b[j]));
                changed.add(true);
                j++;
            }
        }
        final StringBuilder out = new StringBuilder();
        int last = -1;
        for (int line = 0; line < lines.size(); line++) {
            if (near(changed, line)) {
                if (last >= 0 && line > last + 1) {
                    out.append("     ...\n");
                }
                out.append(lines.get(line)).append('\n');
                last = line;
            }
        }
        return out.toString();
    }

    private static boolean near(final List<Boolean> changed, final int line) {
        for (int k = Math.max(0, line - CONTEXT); k <= Math.min(changed.size() - 1, line + CONTEXT); k++) {
            if (changed.get(k)) {
                return true;
            }
        }
        return false;
    }

    private static String normalized(final String text) {
        final String unix = text.replace("\r\n", "\n");
        return unix.endsWith("\n") ? unix : unix + "\n";
    }
}
