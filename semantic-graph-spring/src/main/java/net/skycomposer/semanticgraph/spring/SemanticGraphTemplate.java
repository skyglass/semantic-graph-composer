package net.skycomposer.semanticgraph.spring;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.graph.AgeQuery;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;
import net.skycomposer.semanticgraph.translator.query.SqlQuery;

/**
 * Runs semantic queries and the generated schemas through the application's data source, which reaches the database
 * through SQL Gateway Composer.
 */
public class SemanticGraphTemplate {
    private final JdbcTemplate jdbc;
    private final SemanticGraphTranslator translator;

    /**
     * @param jdbc       the JDBC template of the application's data source
     * @param translator the translator of the semantic model
     */
    public SemanticGraphTemplate(final JdbcTemplate jdbc, final SemanticGraphTranslator translator) {
        this.jdbc = jdbc;
        this.translator = translator;
    }

    /**
     * @param query a semantic query
     * @return its rows from the relational schema, each keyed by attribute name
     */
    public List<Map<String, Object>> query(final SemanticQuery query) {
        final SqlQuery sql = this.translator.toSql(query);
        return this.jdbc.queryForList(sql.statement(), sql.parameters().toArray());
    }

    /**
     * @param query a semantic query
     * @return its rows from the property graph, each keyed by attribute name, with Apache AGE's {@code agtype} values
     */
    public List<Map<String, Object>> queryGraph(final SemanticQuery query) {
        final AgeQuery age = this.translator.toAgeSql(query);
        return age.parameters().isPresent() ? this.jdbc.queryForList(age.sql(), age.parameters().get())
                : this.jdbc.queryForList(age.sql());
    }

    /** Creates the relational schema of the semantic model; statements that already took effect change nothing. */
    public void createRelationalSchema() {
        this.translator.relationalSchema().forEach(this.jdbc::execute);
    }

    /**
     * Creates the property graph of the semantic model in Apache AGE, which the database must have loaded; statements
     * that already took effect change nothing.
     */
    public void createGraphSchema() {
        this.translator.graphSchema().forEach(this.jdbc::execute);
    }

    /** @return the translator of the semantic model */
    public SemanticGraphTranslator translator() {
        return this.translator;
    }
}
