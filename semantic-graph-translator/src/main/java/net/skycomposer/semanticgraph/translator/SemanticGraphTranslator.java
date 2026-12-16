package net.skycomposer.semanticgraph.translator;

import java.util.List;
import java.util.Optional;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.translator.graph.AgeQuery;
import net.skycomposer.semanticgraph.translator.graph.AgeQueryTranslator;
import net.skycomposer.semanticgraph.translator.graph.GraphSchemaTranslator;
import net.skycomposer.semanticgraph.translator.query.CypherQueryTranslator;
import net.skycomposer.semanticgraph.translator.query.GraphQuery;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;
import net.skycomposer.semanticgraph.translator.query.SqlQuery;
import net.skycomposer.semanticgraph.translator.query.SqlQueryTranslator;
import net.skycomposer.semanticgraph.translator.sql.RelationalSchemaTranslator;
import net.skycomposer.semanticgraph.translator.sql.SqlDialect;

/** Every translation of one semantic model, in one place: the schemas of both stores and both forms of a query. */
public final class SemanticGraphTranslator {
    private final SemanticModel model;
    private final RelationalSchemaTranslator relationalSchema;
    private final GraphSchemaTranslator graphSchema;
    private final SqlQueryTranslator sqlQueries;
    private final CypherQueryTranslator cypherQueries;
    private final AgeQueryTranslator ageQueries;

    /**
     * @param model   the semantic model
     * @param dialect the SQL dialect of the database behind the gateway
     * @param schema  the schema of the tables; the connection's search path when empty
     * @param graph   the name of the property graph
     */
    public SemanticGraphTranslator(final SemanticModel model, final SqlDialect dialect, final Optional<String> schema,
            final String graph) {
        this.model = model;
        this.relationalSchema = new RelationalSchemaTranslator(dialect, schema);
        this.graphSchema = new GraphSchemaTranslator(dialect, graph);
        this.sqlQueries = new SqlQueryTranslator(model, dialect);
        this.cypherQueries = new CypherQueryTranslator(model);
        this.ageQueries = new AgeQueryTranslator(dialect, graph);
    }

    /** @return the semantic model */
    public SemanticModel model() {
        return this.model;
    }

    /** @return the statements that create the relational schema */
    public List<String> relationalSchema() {
        return this.relationalSchema.translate(this.model);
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
        return this.sqlQueries.translate(query);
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
     * @return its openCypher wrapped in SQL for Apache AGE
     */
    public AgeQuery toAgeSql(final SemanticQuery query) {
        return this.ageQueries.translate(toCypher(query));
    }
}
