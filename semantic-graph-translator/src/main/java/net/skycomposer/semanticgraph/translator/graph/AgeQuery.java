package net.skycomposer.semanticgraph.translator.graph;

/**
 * An openCypher query wrapped in SQL for Apache AGE, ready for a JDBC statement: its values are Cypher literals, since
 * no driver can bind the parameter map that AGE's {@code cypher()} takes as its third argument through
 * SQL Gateway Composer's own driver (RI-6).
 *
 * @param sql the SQL that calls {@code ag_catalog.cypher}
 */
public record AgeQuery(String sql) {
}
