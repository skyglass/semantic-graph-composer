package net.skycomposer.semanticgraph.spring;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Column;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * The aggregate repositories of an application: each saves, finds, and deletes the instances of one aggregate through
 * the application's data source, so through SQL Gateway Composer, with the statements the SQL module of its database
 * generates from the semantic model, without an ORM (ADR-9, ADR-33, ADR-35).
 */
public final class SemanticGraphRepositories {
    /** The gateway's table of dead letters, when its apply schema is {@code sgc_apply}. */
    public static final String DEAD_LETTERS = "sgc_apply.dead_letter";
    /** The text the version guard's refusal starts with. */
    static final String VERSION_GUARD = "E-SGR-SQL-6";
    private static final Duration POLL = Duration.ofMillis(100);

    /** The first schema generation with an event table for every aggregate with domain events (ADR-38, ADR-39). */
    static final int EVENT_TABLES_GENERATION = 2;

    private final DataSource dataSource;
    private final SemanticModel model;
    private final SqlDatabase database;
    private final Optional<String> schema;
    private final List<Class<?>> aggregateClasses;
    private final Optional<ReleaseUses> uses;
    private final String deadLetters;
    private final Set<String> guarded = ConcurrentHashMap.newKeySet();
    private final int schemaGeneration;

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
        this(dataSource, model, database, schema, uses, DEAD_LETTERS, List.of(aggregateClasses),
                SqlDatabase.SCHEMA_GENERATION);
    }

    private SemanticGraphRepositories(final DataSource dataSource, final SemanticModel model,
            final SqlDatabase database, final Optional<String> schema, final Optional<ReleaseUses> uses,
            final String deadLetters, final List<Class<?>> aggregateClasses, final int schemaGeneration) {
        this.schemaGeneration = schemaGeneration;
        this.dataSource = dataSource;
        this.model = model;
        this.database = database;
        this.schema = schema;
        this.uses = uses;
        this.deadLetters = deadLetters;
        this.aggregateClasses = aggregateClasses;
    }

    /**
     * @param table the gateway's table of dead letters, {@code <apply schema>.dead_letter}, which the application's
     *              login may read
     * @return these repositories, reading the outcome of an asynchronous save from that table
     */
    public SemanticGraphRepositories deadLetters(final String table) {
        return new SemanticGraphRepositories(this.dataSource, this.model, this.database, this.schema, this.uses,
                table, this.aggregateClasses, this.schemaGeneration);
    }

    /**
     * A client that writes with an earlier released semantic model, such as a client of the previous release during a
     * rollout, writes to the schema that release's migration created: a schema of the first generation has no event
     * tables, so its registered domain events are not recorded (ADR-39).
     *
     * @param generation the schema generation of the released model these repositories write with, from its
     *                   released model file; the current one by default
     * @return these repositories, recording domain events only from the schema generation that has event tables
     */
    // [impl -> dsn~released-models-keep-their-schema-generation~1]
    public SemanticGraphRepositories schemaGeneration(final int generation) {
        return new SemanticGraphRepositories(this.dataSource, this.model, this.database, this.schema, this.uses,
                this.deadLetters, this.aggregateClasses, generation);
    }

    /** @return whether the schema these repositories write to has the event tables of their aggregates */
    boolean recordsEvents() {
        return this.schemaGeneration >= EVENT_TABLES_GENERATION;
    }

    /**
     * The outcome of the asynchronous transaction with an idempotency key, once the gateway applied it.
     *
     * @param key the key, as {@link SemanticGraphRepository#idempotencyKey(Object)} gives it
     * @return refused when the gateway kept it as a dead letter, with {@code E-SGR-SPR-7} when another save changed
     *         its first aggregate first and {@code E-SGR-SPR-8} for any other refusal; applied when the aggregate
     *         of the key is stored at its version or a later one, or is gone after its first; pending otherwise
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    public SaveOutcome outcome(final String key) {
        final int last = key.lastIndexOf(':');
        final int first = key.indexOf(':');
        if (first < 0 || last == first) {
            throw new IllegalArgumentException("The idempotency key " + key + " is not <Aggregate>:<identity>:<version>.");
        }
        final String conceptName = key.substring(0, first);
        final String identity = URLDecoder.decode(key.substring(first + 1, last), StandardCharsets.UTF_8);
        final long version = Long.parseLong(key.substring(last + 1));
        final Connection connection = DataSourceUtils.getConnection(this.dataSource);
        try {
            try (PreparedStatement refused = connection.prepareStatement("SELECT sqlstate, message FROM "
                    + this.deadLetters + " WHERE idempotency_key = ? ORDER BY position DESC LIMIT 1")) {
                refused.setString(1, key);
                try (ResultSet row = refused.executeQuery()) {
                    if (row.next()) {
                        return SaveOutcome.refused(refusal(key, row.getString(1), row.getString(2)));
                    }
                }
            }
            final Concept concept = this.model.requireConcept(conceptName);
            final AggregateStatements statements = this.database.aggregateStatements(this.model, conceptName,
                    this.schema, leftOut(concept));
            final int versionColumn = statements.columns().stream().map(Column::name).toList()
                    .indexOf(statements.version().orElseThrow());
            try (PreparedStatement stored = connection.prepareStatement(statements.select())) {
                stored.setObject(1, identity, Types.OTHER);
                try (ResultSet row = stored.executeQuery()) {
                    if (row.next()) {
                        return row.getLong(versionColumn + 1) >= version ? SaveOutcome.APPLIED : SaveOutcome.PENDING;
                    }
                    return version > 1 ? SaveOutcome.APPLIED : SaveOutcome.PENDING;
                }
            }
        } catch (final SQLException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-5", "Reading the outcome of the transaction "
                    + key + " failed: " + exception.getMessage(), "Let the application's login read the gateway's "
                            + "dead letters (" + this.deadLetters + "), or name their table with deadLetters(...)."),
                    exception);
        } finally {
            DataSourceUtils.releaseConnection(connection, this.dataSource);
        }
    }

    /**
     * Waits for the outcome of the asynchronous transaction with an idempotency key.
     *
     * @param key     the key
     * @param timeout how long to wait for the gateway to apply it
     * @return its outcome; pending when the timeout passed first
     */
    public SaveOutcome awaitOutcome(final String key, final Duration timeout) {
        final long until = System.nanoTime() + timeout.toNanos();
        SaveOutcome outcome = outcome(key);
        while (outcome.state() == SaveOutcome.State.PENDING && System.nanoTime() < until) {
            try {
                Thread.sleep(POLL.toMillis());
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return outcome;
            }
            outcome = outcome(key);
        }
        return outcome;
    }

    /**
     * @param exception what the gateway answered to a statement or a commit
     * @return {@code E-SGR-SPR-12} when the gateway refused the transaction because another one holds its idempotency
     *         key ({@code E-SGC-131}, SQLSTATE {@code 22023}): a different transaction under a used key, never a resend
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    static Optional<SemanticGraphException> differentTransactionUnderAUsedKey(final SQLException exception) {
        for (SQLException each = exception; each != null; each = each.getNextException()) {
            final String message = each.getMessage();
            if (GatewayAnswers.differentTransactionUnderAUsedKey(each)) {
                return Optional.of(new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-12", "The gateway refused the "
                        + "transaction and applied none of it: another transaction holds its idempotency key, saved "
                        + "first by another instance or by an earlier attempt that differed: " + message.replaceFirst(
                                "^ERROR:\\s*", ""), "Find the aggregates again and save the change on the stored "
                                        + "version; never resend the refused transaction, and set the time of an event "
                                        + "once per business operation, so that a true resend stays the same."),
                        exception));
            }
        }
        return Optional.empty();
    }

    static SemanticGraphException refusal(final String key, final String sqlState, final String message) {
        if (message != null && message.contains(VERSION_GUARD)) {
            return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-7", "The gateway refused the transaction "
                    + key + " when it applied it, and applied none of its writes: " + message.replaceFirst(
                            "^ERROR:\\s*", ""), "Find the aggregates again, apply the change to what is stored, and "
                                    + "save them again; never send the refused transaction again."));
        }
        return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-8", "The gateway refused the transaction " + key
                + " when it applied it, and applied none of its writes (SQLSTATE " + sqlState + "): " + message,
                "Correct what the database refused, then save the aggregates again with their next version."));
    }

    /**
     * Gives the table of every aggregate with asynchronous writes its version guard, so a stale save of it is refused
     * when the gateway applies it (ADR-35); call it once the migrations ran, before the first transaction. A
     * repository of such an aggregate does it for its own table when asked for outside a transaction.
     *
     * @return these repositories
     * @throws SemanticGraphException {@code E-SGR-SPR-9} when a guard cannot be created
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    public SemanticGraphRepositories guardVersions() {
        for (final Concept concept : this.model.concepts()) {
            if (concept.kind() == ConceptKind.AGGREGATE && concept.asynchronousWrites()) {
                this.database.aggregateStatements(this.model, concept.name(), this.schema, leftOut(concept)).guard()
                        .ifPresent(guard -> guard(concept.name(), guard));
            }
        }
        return this;
    }

    /**
     * Gives an aggregate's table its version guard, once for these repositories; the statement changes nothing when
     * the guard is there already, also when another client created it.
     *
     * @param concept the aggregate
     * @param guard   its version guard
     */
    void guard(final String concept, final String guard) {
        if (!this.guarded.add(concept)) {
            return;
        }
        // One statement on a connection of its own, committed at once (GF-1, which needed autocommit here, is fixed in
        // the pinned gateway, OI-14).
        try (Connection connection = this.dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(guard);
            if (!connection.getAutoCommit()) {
                connection.commit();
            }
        } catch (final SQLException exception) {
            this.guarded.remove(concept);
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-9", "Giving the table of the " + concept
                    + " its version guard failed: " + exception.getMessage() + ".", "Call guardVersions() once the "
                            + "migrations ran and before the first transaction, and let the application's login own "
                            + "the table, as it does when its migrations create it; without the guard a stale "
                            + "asynchronous save would be lost unnoticed."), exception);
        }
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
