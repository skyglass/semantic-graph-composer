package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.GraphSqlQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDialect;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;

/** PostgreSQL with Apache AGE: the first database whose SQL the library generates itself (ADR-33). */
public final class PostgresqlDatabase implements SqlDatabase {
    private final PostgresqlDialect dialect = new PostgresqlDialect();

    @Override
    public String product() {
        return "PostgreSQL";
    }

    /** @return {@code true}: the reached set in {@code WITH RECURSIVE} with {@code UNION} */
    // [impl -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    @Override
    public boolean followsPathsOfAnyLength() {
        return true;
    }

    @Override
    public int spiVersion() {
        return SPI_VERSION;
    }

    @Override
    public SqlDialect dialect() {
        return this.dialect;
    }

    @Override
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public List<String> relationalSchema(final SemanticModel model, final Optional<String> schema,
            final int generation) {
        return new RelationalSchemaTranslator(this.dialect, schema).translate(model, generation);
    }

    @Override
    public List<String> appendOnlyGrants(final SemanticModel model, final Optional<String> schema,
            final String login) {
        return new RelationalSchemaTranslator(this.dialect, schema).appendOnlyGrants(model, login);
    }

    @Override
    public List<String> schemaChange(final ModelChange change, final Optional<String> schema, final int released,
            final int next) {
        return new RelationalSchemaTranslator(this.dialect, schema).change(change, released, next);
    }

    @Override
    public Optional<String> versionGuardCheck(final SemanticModel model, final String concept,
            final Optional<String> schema, final int generation) {
        return new AggregateStatementTranslator(dialect(), schema).guardCheck(model.requireConcept(concept), generation);
    }

    @Override
    public AggregateStatements aggregateStatements(final SemanticModel model, final String concept,
            final Optional<String> schema, final Set<String> leftOut, final int generation) {
        return new AggregateStatementTranslator(dialect(), schema).translate(model, model.requireConcept(concept),
                leftOut, generation);
    }

    @Override
    public SqlQuery query(final SemanticModel model, final SemanticQuery query, final int generation) {
        return new SqlQueryTranslator(model, this.dialect, generation).translate(query);
    }

    @Override
    public GraphSqlQuery graphQuery(final GraphQuery query, final String graph) {
        return new AgeQueryTranslator(this.dialect, graph).translate(query);
    }

    @Override
    public List<String> checkNativeQuery(final SemanticModel model, final String name, final String sql) {
        return new NativeQueryCheck(model).check(name, sql);
    }
}
