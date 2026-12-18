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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;

import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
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
    @Deprecated(since = "0.1.0", forRemoval = true)
    public static final String DEAD_LETTERS = "sgc_apply.dead_letter";
    /** The SQLSTATE of the version guard's refusal (`AggregateStatementTranslator`), which a dead letter keeps. */
    static final String VERSION_GUARD_SQLSTATE = "SGR06";
    /** The longest wait of one `SHOW GATEWAY OUTCOME ... WAIT`: the gateway's read-your-writes timeout. */
    static final Duration LONGEST_WAIT = Duration.ofSeconds(5);
    /** How many keys' expected row counts are remembered, the oldest forgotten first. */
    private static final int REMEMBERED_KEYS = 10_000;
    /** The text the version guard's refusal starts with. */
    static final String VERSION_GUARD = "E-SGR-SQL-6";

    /** The first schema generation with an event table for every aggregate with domain events (ADR-38, ADR-39). */
    static final int EVENT_TABLES_GENERATION = 2;

    private final DataSource dataSource;
    /** For each key of a transaction this process sent: whether each of its statements must change a row. */
    private final Map<String, List<Boolean>> expectations;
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
                SqlDatabase.SCHEMA_GENERATION, Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, false) {
                    private static final long serialVersionUID = 1L;

                    @Override
                    protected boolean removeEldestEntry(final Map.Entry<String, List<Boolean>> eldest) {
                        return size() > REMEMBERED_KEYS;
                    }
                }));
    }

    private SemanticGraphRepositories(final DataSource dataSource, final SemanticModel model,
            final SqlDatabase database, final Optional<String> schema, final Optional<ReleaseUses> uses,
            final String deadLetters, final List<Class<?>> aggregateClasses, final int schemaGeneration,
            final Map<String, List<Boolean>> expectations) {
        this.schemaGeneration = schemaGeneration;
        this.expectations = expectations;
        this.dataSource = dataSource;
        this.model = model;
        this.database = database;
        this.schema = schema;
        this.uses = uses;
        this.deadLetters = deadLetters;
        this.aggregateClasses = aggregateClasses;
    }

    /**
     * @param table the gateway's table of dead letters, no longer read
     * @return these repositories, unchanged: the outcome of an asynchronous save is read with the gateway's
     *         {@code SHOW GATEWAY OUTCOME}, which needs no grant on the dead letters
     * @deprecated the outcome is read with {@code SHOW GATEWAY OUTCOME}; removed in a later version
     */
    @Deprecated(since = "0.1.0", forRemoval = true)
    public SemanticGraphRepositories deadLetters(final String table) {
        return new SemanticGraphRepositories(this.dataSource, this.model, this.database, this.schema, this.uses,
                table, this.aggregateClasses, this.schemaGeneration, this.expectations);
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
                this.deadLetters, this.aggregateClasses, generation, this.expectations);
    }

    /** @return whether the schema these repositories write to has the event tables of their aggregates */
    boolean recordsEvents() {
        return this.schemaGeneration >= EVENT_TABLES_GENERATION;
    }

    /**
     * Remembers what each statement of a transaction this process sent must change, for its outcome.
     *
     * @param key        the transaction's idempotency key
     * @param statements for each statement, in order, whether it must change a row
     */
    void expect(final String key, final List<Boolean> statements) {
        this.expectations.put(key, statements);
    }

    /**
     * The outcome of the asynchronous transaction with an idempotency key, as the gateway answers it now
     * ({@code SHOW GATEWAY OUTCOME}), asked outside any transaction, with the login of the data source.
     *
     * @param key the key, as {@link SemanticGraphRepository#idempotencyKey(Object)} gives it
     * @return pending, applied, unchanged, refused, or unknown
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    public SaveOutcome outcome(final String key) {
        return ask(key, Duration.ZERO);
    }

    /**
     * Waits for the outcome of the asynchronous transaction with an idempotency key: the gateway answers once the
     * transaction is applied or refused, and a wait longer than the gateway's longest is asked again in steps.
     *
     * @param key     the key
     * @param timeout how long to wait for the gateway to apply it
     * @return its outcome; pending when the timeout passed first
     */
    public SaveOutcome awaitOutcome(final String key, final Duration timeout) {
        final long until = System.nanoTime() + timeout.toNanos();
        SaveOutcome outcome = ask(key, Duration.ZERO);
        while (outcome.state() == SaveOutcome.State.PENDING) {
            final Duration left = Duration.ofNanos(until - System.nanoTime());
            if (left.toMillis() <= 0) {
                break;
            }
            outcome = ask(key, left.compareTo(LONGEST_WAIT) > 0 ? LONGEST_WAIT : left);
        }
        return outcome;
    }

    private SaveOutcome ask(final String key, final Duration wait) {
        // A connection of its own, outside the application's transaction: the gateway refuses the statement inside one.
        try (Connection connection = this.dataSource.getConnection()) {
            final String url = connection.getMetaData().getURL();
            if (url != null && url.startsWith(SemanticGraphHibernateProperties.SGC_JDBC_PREFIX)) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-15", "Reading the outcome of the "
                        + "transaction " + key + " needs the gateway's PostgreSQL protocol, and the data source "
                        + "connects with the gateway's own driver.", "Read outcomes through the gateway's PostgreSQL "
                                + "protocol: connect the data source with PostgreSQL's JDBC driver to the gateway's "
                                + "PostgreSQL port, as asynchronous writes need."));
            }
            if (!connection.getAutoCommit()) {
                connection.setAutoCommit(true);
            }
            try (Statement statement = connection.createStatement();
                    ResultSet rows = statement.executeQuery(showOutcome(key, wait))) {
                String[] last = null;
                while (rows.next()) {
                    last = new String[] { rows.getString("state"), rows.getString("row_counts"),
                            rows.getString("sqlstate"), rows.getString("error_code") };
                }
                if (last == null) {
                    return SaveOutcome.UNKNOWN;
                }
                return outcomeOf(key, last[0], last[1], last[2], last[3], Optional.ofNullable(
                        this.expectations.get(key)));
            }
        } catch (final SQLException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-5", "Reading the outcome of the transaction "
                    + key + " failed: " + exception.getMessage(), "Check the connection to the gateway; ask for the "
                            + "outcome outside a transaction, with the login that saved."), exception);
        }
    }

    static String showOutcome(final String key, final Duration wait) {
        final String asked = "SHOW GATEWAY OUTCOME '" + key.replace("'", "''") + "'";
        return wait.toMillis() > 0 ? asked + " WAIT '" + wait.toMillis() + " ms'" : asked;
    }

    /**
     * @param key       the transaction's key
     * @param state     the gateway's state: buffered, applied, or dead letter
     * @param rowCounts an applied transaction's row count of each statement, such as {@code 1,0}; null when unknown
     * @param sqlState  a dead letter's SQLSTATE
     * @param errorCode a dead letter's warning code
     * @param expected  whether each statement must change a row, when this process sent the transaction
     * @return the outcome
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    static SaveOutcome outcomeOf(final String key, final String state, final String rowCounts, final String sqlState,
            final String errorCode, final Optional<List<Boolean>> expected) {
        return switch (state == null ? "" : state) {
        case "buffered" -> SaveOutcome.PENDING;
        case "dead letter" -> SaveOutcome.refused(refusal(key, sqlState, errorCode));
        case "applied" -> {
            final List<Integer> unchanged = unchanged(rowCounts, expected.orElse(List.of()));
            yield unchanged.isEmpty() ? SaveOutcome.APPLIED : SaveOutcome.unchanged(new SemanticGraphException(
                    ErrorMessage.of("E-SGR-SPR-13", "The gateway applied the transaction " + key + ", but its "
                            + "statements " + unchanged + " changed no row: an aggregate it updates or deletes was "
                            + "deleted meanwhile, and the rest of its writes took effect.", "Find the aggregates "
                                    + "again and correct what the rest of the transaction changed, such as with a "
                                    + "reversing booking.")));
        }
        default -> SaveOutcome.UNKNOWN;
        };
    }

    private static List<Integer> unchanged(final String rowCounts, final List<Boolean> expected) {
        final List<Integer> unchanged = new ArrayList<>();
        if (rowCounts == null || rowCounts.isBlank()) {
            return unchanged;
        }
        final String[] counts = rowCounts.split(",");
        for (int index = 0; index < counts.length && index < expected.size(); index++) {
            if (Boolean.TRUE.equals(expected.get(index)) && Long.parseLong(counts[index].strip()) == 0) {
                unchanged.add(index + 1);
            }
        }
        return unchanged;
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
        if (VERSION_GUARD_SQLSTATE.equals(sqlState) || message != null && message.contains(VERSION_GUARD)) {
            final String why = message != null && message.contains(VERSION_GUARD) ? message.replaceFirst(
                    "^ERROR:\\s*", "") : "another save changed one of its aggregates first (the version guard, "
                            + "SQLSTATE " + sqlState + ")";
            return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-7", "The gateway refused the transaction "
                    + key + " when it applied it, and applied none of its writes: " + why, "Find the aggregates "
                            + "again, apply the change to what is stored, and save them again; never send the "
                            + "refused transaction again."));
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
