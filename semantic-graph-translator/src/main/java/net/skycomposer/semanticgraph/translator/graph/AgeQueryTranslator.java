package net.skycomposer.semanticgraph.translator.graph;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.semanticgraph.translator.query.GraphQuery;
import net.skycomposer.semanticgraph.translator.sql.SqlDialect;

/**
 * Wraps an openCypher query in the SQL of Apache AGE (ADR-7), so that the graph is queried through SQL Gateway Composer
 * like any table: {@code SELECT * FROM ag_catalog.cypher('<graph>', $$ <cypher> $$) AS (<column> agtype, ...)}.
 *
 * <p>AGE takes the query's parameters only as a map bound to a prepared statement's parameter of type {@code agtype}.
 * {@code sgc-jdbc} binds every string as {@code character varying}, which AGE refuses, so the translator writes each
 * parameter into the query as an escaped Cypher literal instead (RI-6), and quotes the query with a dollar tag that the
 * query does not contain.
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
     * @return its SQL for Apache AGE, with its parameters as Cypher literals
     */
    // [impl -> dsn~property-graph-on-postgresql-with-apache-age~1]
    public AgeQuery translate(final GraphQuery query) {
        final String cypher = withLiterals(query.cypher(), query.parameters());
        final String tag = dollarTag(cypher);
        final String columns = String.join(", ", query.columns().stream()
                .map(column -> this.dialect.quote(column) + " ag_catalog.agtype").toList());
        return new AgeQuery("SELECT * FROM ag_catalog.cypher(" + this.dialect.literal(this.graph) + ", " + tag + "\n"
                + cypher + "\n" + tag + ") AS (" + columns + ")");
    }

    private static String withLiterals(final String cypher, final Map<String, Object> parameters) {
        final Matcher matcher = PARAMETER.matcher(cypher);
        final StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            final String name = matcher.group(1);
            if (!parameters.containsKey(name)) {
                throw new IllegalArgumentException("The openCypher query names the parameter $" + name
                        + ", which it has no value for.");
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(literal(parameters.get(name))));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * @param value a parameter's value
     * @return its Cypher literal: a number or boolean as it is, null as {@code null}, anything else as a string in
     *         single quotes, with backslashes and single quotes escaped
     */
    static String literal(final Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return "'" + value.toString().replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    /** @return {@code $$}, or the first of {@code $sgc$}, {@code $sgc1$}, ... that the query does not contain */
    private static String dollarTag(final String cypher) {
        if (!cypher.contains("$$")) {
            return "$$";
        }
        String tag = "$sgc$";
        for (int i = 1; cypher.contains(tag); i++) {
            tag = "$sgc" + i + "$";
        }
        return tag;
    }
}
