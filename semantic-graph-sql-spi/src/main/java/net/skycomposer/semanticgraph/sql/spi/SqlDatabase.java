package net.skycomposer.semanticgraph.sql.spi;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.model.change.ModelVersion;
import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;

/**
 * What the library generates for one database, implemented once per database ({@code semantic-graph-sql-postgresql}
 * first) and never by an ORM (ADR-33). The semantic model and the semantic query stay database-neutral.
 */
public interface SqlDatabase {
    /**
     * The generation of the relational schema this library writes (ADR-39): 1, the tables, link tables, and indexes of
     * the concepts; 2 adds the event table of every aggregate with domain events (ADR-38); 3 adds the mark of a deleted
     * aggregate's tombstone to the table of every aggregate with asynchronous writes and a version
     * (keep-a-deleted-aggregate-as-a-tombstone); 4 creates the version guard of every such aggregate in the migration
     * instead of at the application's start (create-the-version-guard-in-the-generated-migration). A released model records
     * the generation its migration was written with, so a released migration is always written the same way again.
     */
    int SCHEMA_GENERATION = 4;

    /** The first schema generation whose tables keep a deleted aggregate as a tombstone. */
    int TOMBSTONES_GENERATION = 3;

    /**
     * The first schema generation whose migrations create the version guards; from it the application's start only
     * checks them ({@link #versionGuardCheck}).
     */
    int GUARDS_GENERATION = 4;

    /**
     * The version of this interface. A plugin implements {@link #spiVersion()} by returning this constant, which the
     * compiler copies into the plugin's class, so the plugin names the version it was built against.
     */
    int SPI_VERSION = 1;

    /** @return the database product, as its JDBC driver names it, such as {@code PostgreSQL} */
    String product();

    /**
     * @return the version of this interface the plugin was built against: {@code return SqlDatabase.SPI_VERSION;},
     *         compiled into the plugin, never computed at run time
     */
    int spiVersion();

    /** @return the column types and quoting of the database */
    SqlDialect dialect();

    /**
     * @param model  a valid semantic model
     * @param schema the schema of the tables; the connection's search path when empty
     * @return the statements that create its tables and indexes, in order; each runs again without effect
     */
    default List<String> relationalSchema(final SemanticModel model, final Optional<String> schema) {
        return relationalSchema(model, schema, SCHEMA_GENERATION);
    }

    /**
     * @param model      a valid semantic model
     * @param schema     the schema of the tables; the connection's search path when empty
     * @param generation the generation of the schema to write, at most {@link #SCHEMA_GENERATION}
     * @return the statements that create its tables and indexes as that generation has them, in order
     */
    List<String> relationalSchema(SemanticModel model, Optional<String> schema, int generation);

    /**
     * @param model   a valid semantic model
     * @param concept the name of an aggregate of it
     * @param schema  the schema of the tables; the connection's search path when empty
     * @return the statements that save, find, and delete one instance of the aggregate
     */
    default AggregateStatements aggregateStatements(final SemanticModel model, final String concept,
            final Optional<String> schema) {
        return aggregateStatements(model, concept, schema, Set.of());
    }

    /**
     * @param model   a valid semantic model
     * @param concept the name of an aggregate of it
     * @param schema  the schema of the tables; the connection's search path when empty
     * @param leftOut the attributes of the aggregate, deprecated for removal, that the client no longer uses: its
     *                statements name none of them, so a next release may drop their columns while this one runs
     *                (ADR-24); an attribute that is not deprecated stays in the statements
     * @return the statements that save, find, and delete one instance of the aggregate
     */
    default AggregateStatements aggregateStatements(final SemanticModel model, final String concept,
            final Optional<String> schema, final Set<String> leftOut) {
        return aggregateStatements(model, concept, schema, leftOut, SCHEMA_GENERATION);
    }

    /**
     * @param model      a valid semantic model
     * @param concept    the name of an aggregate of it
     * @param schema     the schema of the tables; the connection's search path when empty
     * @param leftOut    the attributes deprecated for removal that the client no longer uses
     * @param generation the schema generation of the tables the client writes, from its released model
     * @return the statements that save, find, and delete one instance of the aggregate in tables of that generation
     */
    AggregateStatements aggregateStatements(SemanticModel model, String concept, Optional<String> schema,
            Set<String> leftOut, int generation);

    /**
     * @param model a valid semantic model
     * @param query a semantic query in its words
     * @return the query's SQL, every value a bound parameter
     */
    default SqlQuery query(final SemanticModel model, final SemanticQuery query) {
        return query(model, query, SCHEMA_GENERATION);
    }

    /**
     * @param model      a valid semantic model
     * @param query      a semantic query in its words
     * @param generation the schema generation of the tables it reads: from generation 3 it leaves deleted aggregates
     *                   out of what it asks for, but follows references into them
     * @return the query's SQL, every value a bound parameter
     */
    SqlQuery query(SemanticModel model, SemanticQuery query, int generation);

    /**
     * Whether the plugin answers a step of more than one, the set of identities a path reaches (ADR-57); a plugin that
     * does not is never asked one, and the query is refused before it reaches the database.
     *
     * @return {@code true} when {@link #query} answers a step of more than one; {@code false} by default
     */
    default boolean followsPathsOfAnyLength() {
        return false;
    }

    /**
     * @param query an openCypher query
     * @param graph the name of the property graph
     * @return the SQL that runs it on the database's graph, its values bound as one parameter
     */
    GraphSqlQuery graphQuery(GraphQuery query, String graph);

    /**
     * Checks a native analytical query of the application against the semantic model.
     *
     * @param model the semantic model
     * @param name  the query's name, its file below {@code semanticgraph/queries}
     * @param sql   the query, its values named parameters such as {@code :account}
     * @return every problem as an {@code E-SGR-SQL} message naming the query, its line, and the table or column; empty
     *         when the query may run
     */
    List<String> checkNativeQuery(SemanticModel model, String name, String sql);

    /**
     * @param model a valid semantic model
     * @return the Flyway migration that creates its relational schema in the schema Flyway migrates
     */
    default String migration(final SemanticModel model) {
        return migration(model, SCHEMA_GENERATION);
    }

    /**
     * @param model      a valid semantic model
     * @param generation the generation of the schema to write
     * @return the Flyway migration that creates its relational schema of that generation
     */
    default String migration(final SemanticModel model, final int generation) {
        return "-- Generated by the semantic graph composer from the semantic model for " + product()
                + ". Do not edit.\n\n" + String.join(";\n\n", relationalSchema(model, Optional.empty(), generation))
                + ";\n";
    }

    /**
     * @param change a safe change of a released model
     * @param schema the schema of the tables; the connection's search path when empty
     * @return the statements that change the relational schema of the released model into the compiled model's, in
     *         order; empty when the change leaves the tables as they are
     */
    default List<String> schemaChange(final ModelChange change, final Optional<String> schema) {
        return schemaChange(change, schema, SCHEMA_GENERATION, SCHEMA_GENERATION);
    }

    /**
     * @param change   a safe change of a released model
     * @param schema   the schema of the tables; the connection's search path when empty
     * @param released the schema generation the released model's tables were written with
     * @param next     the schema generation to write the change with
     * @return the statements of the change, and those that bring the released model's tables from the released
     *         generation to the next, in order
     */
    List<String> schemaChange(ModelChange change, Optional<String> schema, int released, int next);

    /**
     * @param model  a valid semantic model
     * @param schema the schema of the tables; the connection's search path when empty
     * @param login  the application's login, when it is not the migration login that owns the tables
     * @return the statements that leave the login only inserts and reads of every table of an append-only aggregate
     *         (ADR-43); empty when the model has none
     */
    List<String> appendOnlyGrants(SemanticModel model, Optional<String> schema, String login);

    /**
     * @param change  a safe change of a released model
     * @param version the version of the compiled model
     * @return the Flyway migration of the change in the schema Flyway migrates: the whole relational schema when the
     *         released model is empty, otherwise only the difference
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    default String migration(final ModelChange change, final ModelVersion version) {
        return migration(change, version, SCHEMA_GENERATION, SCHEMA_GENERATION);
    }

    /**
     * @param change   a safe change of a released model
     * @param version  the version of the compiled model
     * @param released the schema generation of the released model's migrations
     * @param next     the schema generation of this migration
     * @return the Flyway migration of the change, as {@link #migration(ModelChange, ModelVersion)}, of the given
     *         generations
     */
    // [impl -> dsn~released-models-keep-their-schema-generation~1]
    default String migration(final ModelChange change, final ModelVersion version, final int released,
            final int next) {
        if (change.previous().concepts().isEmpty()) {
            return migration(change.next(), next);
        }
        return "-- Generated by the semantic graph composer from the change of the semantic model to version " + version
                + " for " + product() + ". Do not edit.\n\n"
                + String.join(";\n\n", schemaChange(change, Optional.empty(), released, next)) + ";\n";
    }

    /**
     * @param model      a valid semantic model
     * @param concept    an aggregate of it with asynchronous writes and a version
     * @param schema     the schema of the tables; the connection's search path when empty
     * @param generation the schema generation of its table
     * @return a query that answers one boolean: true when the table has the version guard, and from generation 3 the
     *         insert guard, that this library writes; empty when the database has no such check
     */
    default Optional<String> versionGuardCheck(final SemanticModel model, final String concept,
            final Optional<String> schema, final int generation) {
        return Optional.empty();
    }
}
