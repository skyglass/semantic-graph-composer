package net.skycomposer.semanticgraph.translator.sql;

import net.skycomposer.semanticgraph.annotation.Datatype;

/** What differs between the SQL of the databases behind SQL Gateway Composer. */
public interface SqlDialect {
    /**
     * @param type a datatype
     * @return its column type
     */
    String columnType(Datatype type);

    /**
     * @param identifier a table, column, or index name
     * @return the identifier quoted for the dialect
     */
    String quote(String identifier);

    /**
     * @param text a string value
     * @return the value as a string literal of the dialect
     */
    default String literal(final String text) {
        return "'" + text.replace("'", "''") + "'";
    }
}
