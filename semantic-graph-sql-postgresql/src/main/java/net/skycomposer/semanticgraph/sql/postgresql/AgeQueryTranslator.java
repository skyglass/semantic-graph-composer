package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;
import net.skycomposer.semanticgraph.sql.spi.GraphSqlQuery;

/**
 * Wraps an openCypher query in the SQL of Apache AGE (ADR-7), so that the graph is queried through SQL Gateway Composer
 * like any table: {@code SELECT * FROM ag_catalog.cypher('<graph>', $$ <cypher> $$, ?) AS (<column> agtype, ...)}.
 *
 * <p>The query's values stay parameters, as in SQL (RI-6): the query names them {@code $p0}, {@code $p1}, ..., and they
 * are bound as one map, the {@code cypher()} function's third argument. AGE takes that argument only as a parameter of
 * type {@code agtype}, which PostgreSQL infers when the parameter is bound without a type; a cast is refused.
 */
public final class AgeQueryTranslator {
    private static final Pattern PARAMETER = Pattern.compile("\\$(p\\d+)\\b");

    private final SqlDialect dialect;
    private final String graph;

    /**
     * @param dialect the SQL dialect of the literals and identifiers
     * @param graph   the name of the graph
     */
    public AgeQueryTranslator(final SqlDialect dialect, final String graph) {
        this.dialect = dialect;
        this.graph = graph;
    }

    /**
     * @param query an openCypher query
     * @return its SQL for Apache AGE, and its parameter map when it has values
     */
    // [impl -> dsn~property-graph-on-postgresql-with-apache-age~1]
    public GraphSqlQuery translate(final GraphQuery query) {
        final Optional<String> parameters = parameterMap(query.cypher(), query.parameters());
        final String tag = dollarTag(query.cypher());
        final String columns = String.join(", ", query.columns().stream()
                .map(column -> this.dialect.quote(column) + " ag_catalog.agtype").toList());
        return new GraphSqlQuery("SELECT * FROM ag_catalog.cypher(" + this.dialect.literal(this.graph) + ", " + tag + "\n"
                + query.cypher() + "\n" + tag + (parameters.isPresent() ? ", ?" : "") + ") AS (" + columns + ")",
                parameters);
    }

    private static Optional<String> parameterMap(final String cypher, final Map<String, Object> parameters) {
        final Map<String, Object> named = new TreeMap<>();
        final Matcher matcher = PARAMETER.matcher(cypher);
        while (matcher.find()) {
            final String name = matcher.group(1);
            if (!parameters.containsKey(name)) {
                throw new IllegalArgumentException("The openCypher query names the parameter $" + name
                        + ", which it has no value for.");
            }
            named.put(name, parameters.get(name));
        }
        if (named.isEmpty()) {
            return Optional.empty();
        }
        final StringBuilder json = new StringBuilder("{");
        named.forEach((name, value) -> {
            if (json.length() > 1) {
                json.append(", ");
            }
            string(json, name);
            json.append(": ").append(value(value));
        });
        return Optional.of(json.append('}').toString());
    }

    /**
     * @param value a parameter's value
     * @return its {@code agtype} text: a number or boolean as it is, null as {@code null}, anything else as a JSON string
     */
    static String value(final Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return string(new StringBuilder(), value.toString()).toString();
    }

    private static StringBuilder string(final StringBuilder json, final String text) {
        json.append('"');
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            switch (c) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (c < 0x20) {
                        json.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        json.append(c);
                    }
                }
            }
        }
        return json.append('"');
    }

    /** @return {@code $$}, or the first of {@code $sgr$}, {@code $sgr1$}, ... that the query does not contain */
    private static String dollarTag(final String cypher) {
        if (!cypher.contains("$$")) {
            return "$$";
        }
        String tag = "$sgr$";
        for (int i = 1; cypher.contains(tag); i++) {
            tag = "$sgr" + i + "$";
        }
        return tag;
    }
}
