package net.skycomposer.semanticgraph.translator.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A SQL statement with its positional parameters ({@code ?}), ready for a JDBC prepared statement.
 *
 * @param statement  the statement
 * @param parameters the values of its parameters, in order
 */
public record SqlQuery(String statement, List<Object> parameters) {
    /** Copies the parameters, which may hold {@code null}. */
    public SqlQuery {
        parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
    }
}
