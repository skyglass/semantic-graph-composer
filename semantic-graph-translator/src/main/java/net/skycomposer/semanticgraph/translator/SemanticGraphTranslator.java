package net.skycomposer.semanticgraph.translator;

import java.util.List;
import java.util.Optional;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.GraphSqlQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;
import net.skycomposer.semanticgraph.translator.graph.GraphSchemaTranslator;
import net.skycomposer.semanticgraph.translator.query.CypherQueryTranslator;

/**
 * Every translation of one semantic model, in one place: the schemas of both stores and both forms of a query. The SQL
 * comes from the module of the database (ADR-33); the openCypher is neutral.
 */
public final class SemanticGraphTranslator {
    private final SemanticModel model;
    private final SqlDatabase database;
    private final Optional<String> schema;
    private final String graph;
    private final GraphSchemaTranslator graphSchema;
    private final CypherQueryTranslator cypherQueries;

    /**
     * @param model    the semantic model
     * @param database the module of the database behind the gateway, such as {@code PostgresqlDatabase}
     * @param schema   the schema of the tables; the connection's search path when empty
     * @param graph    the name of the property graph
     */
    public SemanticGraphTranslator(final SemanticModel model, final SqlDatabase database,
            final Optional<String> schema, final String graph) {
        this.model = model;
        this.database = database;
        this.schema = schema;
        this.graph = graph;
        this.graphSchema = new GraphSchemaTranslator(database.dialect(), graph);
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

    /** @return the statements that create the property graph */
    public List<String> graphSchema() {
        return this.graphSchema.translate(this.model);
    }

    /**
     * @param query a semantic query
     * @return its SQL
     */
    public SqlQuery toSql(final SemanticQuery query) {
        return this.database.query(this.model, query);
    }

    /**
     * @param query a semantic query
     * @return its openCypher
     */
    public GraphQuery toCypher(final SemanticQuery query) {
        return this.cypherQueries.translate(query);
    }

    /**
     * @param query a semantic query
     * @return its openCypher wrapped in the database's SQL, such as Apache AGE's {@code cypher()}
     */
    public GraphSqlQuery toGraphSql(final SemanticQuery query) {
        return this.database.graphQuery(toCypher(query), this.graph);
    }
}
