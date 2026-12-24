package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * No production class builds a statement by joining a variable into its SQL, except the builders that take every name
 * from the model and quote it through the dialect: a name joined into a statement goes through a quoting function
 * ({@code q}, {@code quote}, {@code literal}, {@code qualified}), and a value is bound (ADR-52); a statement is never
 * completed by {@code formatted}, {@code String.format}, or an unquoted {@code append}. The test kits, which
 * build their fixtures from constants and generated values, are outside the rule.
 */
class SqlStatementsArchitectureTest {
    /** A string literal that starts a statement. */
    private static final Pattern STATEMENT = Pattern.compile(
            "\"\\s*(CREATE|ALTER|DROP|GRANT|REVOKE|INSERT|UPDATE|DELETE|SELECT|TRUNCATE|COMMENT|WITH)\\b");
    /** An operand of a join: a name, a field, or a call, with the literals already blanked out. */
    private static final String OPERAND = "[A-Za-z_][\\w.]*(?:\\((?:[^()]|\\([^()]*\\))*\\))?";
    private static final Pattern JOINED = Pattern.compile("(" + OPERAND + ")\\s*\\+(?![=+])|(?<![+])\\+\\s*(" + OPERAND
            + ")");
    /** A statement completed by a format or a builder instead of a join. */
    private static final Pattern FORMATTED = Pattern.compile("\\.formatted\\(|String\\.format\\(");
    private static final Pattern APPENDED = Pattern.compile("\\.append\\(\\s*(" + OPERAND + ")\\s*\\)");
    private static final Pattern QUOTED = Pattern.compile("(?:[\\w.]*\\.)?(?:q|quote|literal|qualified)\\(.*");
    /** The builders, reviewed and tested for their quoting, and the dialect itself. */
    private static final String POSTGRESQL = "semantic-graph-sql-postgresql/src/main/java/net/skycomposer/semanticgraph/sql/postgresql/";
    private static final Set<String> BUILDERS = Set.of(POSTGRESQL + "AggregateStatementTranslator.java",
            POSTGRESQL + "RelationalSchemaTranslator.java", POSTGRESQL + "SqlQueryTranslator.java",
            POSTGRESQL + "AgeQueryTranslator.java", POSTGRESQL + "PostgresqlDialect.java",
            "semantic-graph-translator/src/main/java/net/skycomposer/semanticgraph/translator/graph/GraphSchemaTranslator.java");
    private static final Set<String> TEST_KITS = Set.of("semantic-graph-test", "semantic-graph-test-gateway");

    // [utest -> dsn~every-name-in-generated-sql-quoted-by-the-dialect~1]
    @Test
    void noProductionClassJoinsAnUnquotedNameIntoItsSql() throws IOException {
        final Path root = Path.of("..").toAbsolutePath().normalize();
        final List<String> joined = new ArrayList<>();
        try (Stream<Path> modules = Files.list(root)) {
            final List<Path> sources = modules.filter(module -> module.getFileName().toString().startsWith(
                    "semantic-graph-") && !TEST_KITS.contains(module.getFileName().toString())).map(module -> module
                            .resolve("src/main/java")).filter(Files::isDirectory).toList();
            assertThat(sources).as("the production sources of the modules").isNotEmpty();
            sources.stream().flatMap(SqlStatementsArchitectureTest::javaFiles).filter(file -> !BUILDERS.contains(root
                    .relativize(file).toString().replace('\\', '/'))).forEach(file -> joined.addAll(unquoted(root.relativize(file)
                            .toString(), read(file))));
        }
        assertThat(joined).as("statements with a joined name that no quoting function wrote").isEmpty();
    }

    @Test
    void findsAJoinedNameAndAcceptsAQuotedOne() {
        assertThat(unquoted("Example.java", "run(\"GRANT USAGE ON SCHEMA \" + schema + \" TO \" + q(login));"))
                .singleElement().asString().contains("Example.java:1", "schema");
        assertThat(unquoted("Example.java", "run(\"GRANT \" + q(group) + \" TO \" + this.dialect.quote(role));"))
                .isEmpty();
        assertThat(unquoted("Example.java", "// \"DROP TABLE \" + table is only a comment\nint a = b + c;"))
                .isEmpty();
        assertThat(unquoted("Example.java", "removed += update(\"DELETE FROM \" + q(name.schema()));")).isEmpty();
        assertThat(unquoted("Example.java", "run(\"DROP TABLE %s\".formatted(table));")).singleElement().asString()
                .contains("formatted");
        assertThat(unquoted("Example.java", "run(String.format(\"DROP TABLE %s\", table));")).hasSize(1);
        assertThat(unquoted("Example.java", "sql.append(\"DELETE FROM \").append(table);")).singleElement()
                .asString().contains("table");
        assertThat(unquoted("Example.java", "sql.append(\"DELETE FROM \").append(q(table));")).isEmpty();
    }

    /** @return every operand joined into a statement without a quoting function, as {@code file:line operand} */
    static List<String> unquoted(final String file, final String source) {
        final String code = source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\\n]*", "");
        final List<String> found = new ArrayList<>();
        int start = 0;
        for (final String statement : code.split(";", -1)) {
            if (STATEMENT.matcher(statement).find()) {
                // Blank every literal, so only the joined operands are left.
                final String operands = statement.replaceAll("\"(?:[^\"\\\\]|\\\\.)*\"", "S");
                if (FORMATTED.matcher(operands).find()) {
                    found.add(file + ":" + (code.substring(0, start).chars().filter(c -> c == '\n').count() + 1)
                            + " a formatted statement");
                }
                final Matcher appended = APPENDED.matcher(operands);
                while (appended.find()) {
                    if (!appended.group(1).equals("S") && !QUOTED.matcher(appended.group(1)).matches()) {
                        found.add(file + ":" + (code.substring(0, start).chars().filter(c -> c == '\n').count() + 1)
                                + " " + appended.group(1));
                    }
                }
                final Matcher join = JOINED.matcher(operands);
                while (join.find()) {
                    final String operand = join.group(1) != null ? join.group(1) : join.group(2);
                    if (!operand.equals("S") && !QUOTED.matcher(operand).matches()) {
                        final long line = code.substring(0, start).chars().filter(c -> c == '\n').count() + 1
                                + statement.substring(0, Math.max(0, statement.indexOf(operand))).chars().filter(
                                        c -> c == '\n').count();
                        found.add(file + ":" + line + " " + operand);
                    }
                }
            }
            start += statement.length() + 1;
        }
        return found;
    }

    private static Stream<Path> javaFiles(final Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList().stream();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
