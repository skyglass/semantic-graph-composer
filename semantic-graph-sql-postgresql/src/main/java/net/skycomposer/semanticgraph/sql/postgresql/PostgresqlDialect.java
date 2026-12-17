package net.skycomposer.semanticgraph.sql.postgresql;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;

/** The SQL of PostgreSQL, the first database behind SQL Gateway Composer. */
public final class PostgresqlDialect implements SqlDialect {
    @Override
    // [impl -> dsn~concepts-mapped-to-tables-and-link-tables~1]
    public String columnType(final Datatype type) {
        return switch (type) {
        case TEXT -> "TEXT";
        case INTEGER -> "INTEGER";
        case BIGINT -> "BIGINT";
        case DECIMAL -> "NUMERIC";
        case DOUBLE -> "DOUBLE PRECISION";
        case BOOLEAN -> "BOOLEAN";
        case DATE -> "DATE";
        case TIMESTAMP -> "TIMESTAMP WITH TIME ZONE";
        case UUID -> "UUID";
        case JSON -> "JSONB";
        case INFERRED -> throw new IllegalArgumentException("An attribute of a semantic model has a datatype.");
        };
    }

    @Override
    public String quote(final String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }
}
