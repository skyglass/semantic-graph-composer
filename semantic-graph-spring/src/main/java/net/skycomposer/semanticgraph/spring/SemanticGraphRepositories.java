package net.skycomposer.semanticgraph.spring;

import net.skycomposer.semanticgraph.model.Concept;
import java.util.Set;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * The aggregate repositories of an application: each saves, finds, and deletes the instances of one aggregate through
 * the application's data source, so through SQL Gateway Composer, with the statements the SQL module of its database
 * generates from the semantic model, without an ORM (ADR-9, ADR-33, ADR-35).
 */
public final class SemanticGraphRepositories {
    private final DataSource dataSource;
    private final SemanticModel model;
    private final SqlDatabase database;
    private final Optional<String> schema;
    private final List<Class<?>> aggregateClasses;
    private final Optional<ReleaseUses> uses;

    /**
     * @param dataSource       the application's data source; for aggregates with asynchronous writes it reaches the
     *                         gateway's PostgreSQL protocol, the one on which the gateway reads its markers (RI-10)
     * @param model            the semantic model
     * @param database         the SQL module of the database
     * @param schema           the schema of the tables; the connection's search path when empty
     * @param aggregateClasses the concrete classes of the aggregates, which a reference to an abstract base class
     *                         (such as a generated {@code AccountBase}) is loaded as; the uses file of the client's
     *                         release is found with the class loader of the first
     */
    public SemanticGraphRepositories(final DataSource dataSource, final SemanticModel model,
            final SqlDatabase database, final Optional<String> schema, final Class<?>... aggregateClasses) {
        this(dataSource, model, database, schema, ReleaseUses.of(aggregateClasses.length == 0
                ? SemanticGraphRepositories.class.getClassLoader() : aggregateClasses[0].getClassLoader()),
                aggregateClasses);
    }

    /**
     * @param dataSource       the application's data source
     * @param model            the semantic model
     * @param database         the SQL module of the database
     * @param schema           the schema of the tables; the connection's search path when empty
     * @param uses             the deprecated members the client's release still uses; the others are left out of the
     *                         statements; when empty, every attribute stays in them
     * @param aggregateClasses the concrete classes of the aggregates
     */
    public SemanticGraphRepositories(final DataSource dataSource, final SemanticModel model,
            final SqlDatabase database, final Optional<String> schema, final Optional<ReleaseUses> uses,
            final Class<?>... aggregateClasses) {
        this.dataSource = dataSource;
        this.model = model;
        this.database = database;
        this.schema = schema;
        this.uses = uses;
        this.aggregateClasses = List.of(aggregateClasses);
    }

    /**
     * @param <T>  the aggregate's class
     * @param <I>  the class of its identity
     * @param type the aggregate's concrete class, or a subclass of its annotated class
     * @return its repository
     * @throws net.skycomposer.semanticgraph.model.SemanticGraphException {@code E-SGR-SPR-4} when the class is no
     *         aggregate of the semantic model or has a relationship the repository does not save
     */
    public <T, I> SemanticGraphRepository<T, I> repository(final Class<T> type) {
        return new SemanticGraphRepository<>(this, type);
    }

    DataSource dataSource() {
        return this.dataSource;
    }

    SemanticModel model() {
        return this.model;
    }

    SqlDatabase database() {
        return this.database;
    }

    Optional<String> schema() {
        return this.schema;
    }

    /**
     * @param concept an aggregate
     * @return its deprecated attributes the client's release no longer uses
     */
    Set<String> leftOut(final Concept concept) {
        return this.uses.map(release -> release.leftOut(concept)).orElse(Set.of());
    }

    /**
     * @param declared the declared class of a reference
     * @return the class to load it as: a registered aggregate class that is one, or the declared class when it is
     *         concrete
     */
    Optional<Class<?>> concrete(final Class<?> declared) {
        for (final Class<?> registered : this.aggregateClasses) {
            if (declared.isAssignableFrom(registered)) {
                return Optional.of(registered);
            }
        }
        return java.lang.reflect.Modifier.isAbstract(declared.getModifiers()) || declared.isInterface()
                ? Optional.empty() : Optional.of(declared);
    }
}
