package net.skycomposer.semanticgraph.translator;

import java.util.List;
import java.util.Optional;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.QueryPath;
import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;
import net.skycomposer.semanticgraph.translator.query.CypherQueryTranslator;

/**
 * Every translation of one semantic model, in one place: its relational schema and the SQL of its queries, from the
 * module of the database (ADR-33), and the openCypher that shows a query (ADR-57).
 */
public final class SemanticGraphTranslator {
    private final SemanticModel model;
    private final SqlDatabase database;
    private final Optional<String> schema;
    private final CypherQueryTranslator cypherQueries;
    private final int generation;

    /**
     * @param model    the semantic model
     * @param database the module of the database behind the gateway, such as {@code PostgresqlDatabase}
     * @param schema   the schema of the tables; the connection's search path when empty
     */
    public SemanticGraphTranslator(final SemanticModel model, final SqlDatabase database,
            final Optional<String> schema) {
        this(model, database, schema, SqlDatabase.SCHEMA_GENERATION);
    }

    /**
     * @param model      the semantic model
     * @param database   the module of the database behind the gateway
     * @param schema     the schema of the tables; the connection's search path when empty
     * @param generation the schema generation of the tables its queries read, from the client's released model
     */
    public SemanticGraphTranslator(final SemanticModel model, final SqlDatabase database,
            final Optional<String> schema, final int generation) {
        this.generation = generation;
        this.model = model;
        this.database = database;
        this.schema = schema;
        this.cypherQueries = new CypherQueryTranslator(model);
    }

    /** @return the semantic model */
    public SemanticModel model() {
        return this.model;
    }

    /** @return the module of the database */
    public SqlDatabase database() {
        return this.database;
    }

    /** @return the statements that create the relational schema */
    public List<String> relationalSchema() {
        return this.database.relationalSchema(this.model, this.schema);
    }

    /**
     * @param query a semantic query
     * @return its SQL
     */
    // [impl -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    public SqlQuery toSql(final SemanticQuery query) {
        if (!this.database.followsPathsOfAnyLength() && QueryPath.resolve(this.model, query).steps().stream()
                .anyMatch(step -> !step.length().isOne())) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SQL-13", "The database plugin "
                    + this.database.product() + " does not answer a path of more than one step.", "Follow the"
                            + " relationship one step at a time, or use a plugin that declares paths of any length."));
        }
        return this.database.query(this.model, query, this.generation);
    }

    /**
     * @param query a semantic query
     * @return its openCypher, to show it; parsing it gives back the same query (ADR-57)
     */
    public GraphQuery toCypher(final SemanticQuery query) {
        return this.cypherQueries.translate(query);
    }

}
