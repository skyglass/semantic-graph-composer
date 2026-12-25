package net.skycomposer.moneytrail;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringWriter;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.model.NextStep;

/**
 * The user guide's page on the aggregate repository cannot drift from the library: its Java snippets compile against
 * the library and Money Trail's classes, and its table of error codes lists every code of the repository and of the
 * native-query check with the mitigation of its {@code ErrorMessage} (guide-client-developers-through-the-aggregate-repository).
 */
class UserGuideSnippetsTest {
    private static final Path PAGE = Path.of("../doc/user-guide/aggregate-repository.md");
    private static final List<Path> SOURCES = List.of(Path.of("../semantic-graph-spring/src/main/java"),
            Path.of("../semantic-graph-sql-postgresql/src/main/java"), Path.of("../semantic-graph-sql-spi/src/main/java"));
    private static final Pattern JAVA = Pattern.compile("```java\\n(.*?)```", Pattern.DOTALL);
    private static final Pattern TYPE = Pattern.compile("^(public )?(record|class|interface|enum) ", Pattern.MULTILINE);
    private static final Pattern CODE = Pattern.compile("E-SGR-(SPR|SQL)-\\d+");
    private static final Pattern ROW = Pattern.compile("^\\| `(E-SGR-(?:SPR|SQL)-\\d+)` \\| [^|]* \\| ([^|]*) \\| ([^|]*) \\|$",
            Pattern.MULTILINE);
    private static final String IMPORTS = """
            package snippets;

            import java.math.BigDecimal;
            import java.time.Duration;
            import java.time.Instant;
            import java.util.List;
            import java.util.Map;
            import java.util.Optional;
            import java.util.UUID;

            import javax.sql.DataSource;

            import org.springframework.jdbc.core.JdbcTemplate;
            import org.springframework.jdbc.datasource.DataSourceTransactionManager;
            import org.springframework.transaction.support.TransactionTemplate;

            import net.skycomposer.moneytrail.*;
            import net.skycomposer.semanticgraph.annotation.DomainEvent;
            import net.skycomposer.semanticgraph.annotation.RecordedAt;
            import net.skycomposer.semanticgraph.model.NextStep;
            import net.skycomposer.semanticgraph.model.SemanticModel;
            import net.skycomposer.semanticgraph.model.SemanticModels;
            import net.skycomposer.semanticgraph.spring.*;
            import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
            import net.skycomposer.semanticgraph.sql.spi.WriteMarker;
            import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
            """;

    @Test
    @DisplayName("Every Java snippet of the page compiles, in the order of the page, against the library and Money Trail")
    void everySnippetCompiles(@TempDir final Path classes) throws IOException {
        final List<String> statements = new ArrayList<>();
        final List<JavaFileObject> units = new ArrayList<>();
        final Matcher snippet = JAVA.matcher(Files.readString(PAGE));
        while (snippet.find()) {
            final String code = snippet.group(1);
            if (TYPE.matcher(code).find()) {
                final Matcher name = Pattern.compile("(?:record|class|interface|enum) (\\w+)").matcher(code);
                assertThat(name.find()).isTrue();
                units.add(source(name.group(1), IMPORTS + code));
            } else {
                statements.add(code);
            }
        }
        assertThat(statements).as("the page's statements").isNotEmpty();
        units.add(source("Story", IMPORTS + "class Story {\n    void story(DataSource dataSource) throws Exception {\n"
                + String.join("\n", statements) + "\n    }\n}\n"));
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        final StringWriter errors = new StringWriter();
        final String classPath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        final boolean compiled = compiler.getTask(errors, null, null, List.of("-proc:none", "-classpath", classPath,
                "-d", classes.toString()), null, units).call();
        assertThat(compiled).as(errors.toString()).isTrue();
    }

    @Test
    @DisplayName("The page lists every E-SGR-SPR and E-SGR-SQL code with the mitigation of its ErrorMessage")
    void everyErrorCodeWithItsMitigation() throws IOException {
        final String sources = sources();
        final Map<String, String> rows = new TreeMap<>();
        final Matcher row = ROW.matcher(Files.readString(PAGE));
        while (row.find()) {
            rows.put(row.group(1), row.group(2).strip());
            // The next step the page names is the library's own (NextStep).
            assertThat(row.group(3).strip()).as(row.group(1)).isEqualTo(NextStep.of(row.group(1))
                    .map(step -> "`" + step + "`").orElse("none (the build)"));
        }
        final TreeSet<String> codes = new TreeSet<>();
        CODE.matcher(sources).results().forEach(found -> codes.add(found.group()));
        assertThat(rows.keySet()).containsExactlyInAnyOrderElementsOf(codes);
        rows.forEach((code, mitigation) -> {
            // A mitigation joins its ErrorMessage's sentences; a value the message fills in is written <like this>.
            for (final String fragment : mitigation.split("<[^>]+>|(?<=\\.) (?=[A-Z])")) {
                if (fragment.strip().length() > 2) {
                    assertThat(sources).as(code).contains(fragment.strip());
                }
            }
        });
    }

    /** @return the library's sources, each string literal joined with the next one it is concatenated with */
    private static String sources() throws IOException {
        final StringBuilder text = new StringBuilder();
        for (final Path root : SOURCES) {
            try (Stream<Path> files = Files.walk(root)) {
                for (final Path file : files.filter(path -> path.toString().endsWith(".java")).sorted().toList()) {
                    text.append(Files.readString(file)).append('\n');
                }
            }
        }
        return text.toString().replaceAll("\"\\s*\\+\\s*\"", "");
    }

    private static JavaFileObject source(final String name, final String code) {
        return new SimpleJavaFileObject(URI.create("string:///snippets/" + name + ".java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(final boolean ignoreEncodingErrors) {
                return code;
            }
        };
    }
}
