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
import net.skycomposer.semanticgraph.model.Names;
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
    /** The SQLSTATE of the version guard's refusal of a write of a deleted aggregate. */
    static final String DELETED_SQLSTATE = "SGR07";
    /** The SQLSTATE of the trigger's refusal of an update or delete of an append-only aggregate (ADR-43). */
    static final String APPEND_ONLY_SQLSTATE = "SGR08";
    /** The SQLSTATE of a second row with a used primary key. */
    static final String DUPLICATE_KEY_SQLSTATE = "23505";
    /** The longest wait of one `SHOW GATEWAY OUTCOME ... WAIT`: the gateway's read-your-writes timeout. */
    static final Duration LONGEST_WAIT = Duration.ofSeconds(5);
    private static final org.apache.commons.logging.Log LOG = org.apache.commons.logging.LogFactory.getLog(
            SemanticGraphRepositories.class);
    /** How many keys' expected row counts are remembered, the oldest forgotten first. */
    private static final int REMEMBERED_KEYS = 10_000;
    /** The deadline of an asynchronous transaction when the application sets none. */
    public static final Duration DEFAULT_DEADLINE = Duration.ofSeconds(30);
    /** The SQLSTATE of a cancelled statement, such as a commit that timed out. */
    static final String CANCELLED = "57014";
    /** The text the version guard's refusal starts with. */
    static final String VERSION_GUARD = "E-SGR-SQL-6";

    /** The first schema generation with an event table for every aggregate with domain events (ADR-38, ADR-39). */
    static final int EVENT_TABLES_GENERATION = 2;

    private final DataSource dataSource;
    /** For each key of a transaction this process sent: whether each of its statements must change a row. */
    private final Map<String, List<Boolean>> expectations;
    /** For each base key of a transaction this process sent: its attempts, and whether the last was read refused. */
    private final Map<String, Attempt> attempts;
    private final Duration deadline;
    private final SemanticModel model;
    private final SqlDatabase database;
    private final Optional<String> schema;
    private final List<Class<?>> aggregateClasses;
    private final Optional<ReleaseUses> uses;
    private final String deadLetters;
    /** The aggregates whose table has its guard, shared by every copy of these repositories. */
    private final Set<String> guarded;
    private final int schemaGeneration;
    /** When deletes leave tombstones: by the release before the client's, or as the application switched it. */
    private final TombstoneRule tombstoneRule;
    /** Which connection the data source reaches, as {@link #connection(String)} told; the gateway until then. */
    private final ConnectionKind connection;
    /** The warnings of the start on this connection. */
    private final List<String> warnings;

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
                SqlDatabase.SCHEMA_GENERATION, remembered(), remembered(), DEFAULT_DEADLINE, ConcurrentHashMap.newKeySet(),
                new TombstoneRule(ReleaseUses.previousGeneration(aggregateClasses.length == 0
                        ? SemanticGraphRepositories.class.getClassLoader() : aggregateClasses[0].getClassLoader()),
                        Optional.empty()), ConnectionKind.GATEWAY, List.of());
    }

    private static <V> Map<String, V> remembered() {
        return Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, false) {
            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(final Map.Entry<String, V> eldest) {
                return size() > REMEMBERED_KEYS;
            }
        });
    }

    private SemanticGraphRepositories(final DataSource dataSource, final SemanticModel model,
            final SqlDatabase database, final Optional<String> schema, final Optional<ReleaseUses> uses,
            final String deadLetters, final List<Class<?>> aggregateClasses, final int schemaGeneration,
            final Map<String, List<Boolean>> expectations, final Map<String, Attempt> attempts,
            final Duration deadline, final Set<String> guarded, final TombstoneRule tombstoneRule,
            final ConnectionKind connection, final List<String> warnings) {
        this.connection = connection;
        this.warnings = List.copyOf(warnings);
        this.guarded = guarded;
        this.tombstoneRule = tombstoneRule;
        this.schemaGeneration = schemaGeneration;
        this.expectations = expectations;
        this.attempts = attempts;
        this.deadline = deadline;
        this.dataSource = dataSource;
        this.model = model;
        this.database = database;
        this.schema = schema;
        this.uses = uses;
        this.deadLetters = deadLetters;
        this.aggregateClasses = aggregateClasses;
    }

    /**
     * Tells which connection the data source reaches, once at start, and writes on it: on the database itself every
     * aggregate is written synchronously, with one warning naming those with asynchronous writes (ADR-53).
     *
     * @param configured the configured connection, {@code semantic-graph.connection}: {@code gateway}, {@code database},
     *                   or empty to take what the probe tells
     * @return these repositories on the connection the data source reaches
     */
    // [impl -> dsn~the-databases-own-driver-as-a-second-connection~1]
    public SemanticGraphRepositories connection(final String configured) {
        final ConnectionKind reached = ConnectionKind.of(this.dataSource, configured);
        if (reached == ConnectionKind.GATEWAY) {
            return new SemanticGraphRepositories(this.dataSource, this.model, this.database, this.schema, this.uses,
                    this.deadLetters, this.aggregateClasses, this.schemaGeneration, this.expectations, this.attempts,
                    this.deadline, this.guarded, this.tombstoneRule, reached, List.of());
        }
        final List<String> asynchronous = this.model.concepts().stream().filter(Concept::asynchronousWrites)
                .map(Concept::name).toList();
        final List<String> warnings = asynchronous.isEmpty() ? List.of() : List.of(ErrorMessage.of("W-SGR-SPR-1",
                "The aggregates " + asynchronous + " have asynchronous writes, which exist only through SQL Gateway "
                        + "Composer, and the data source reaches the database itself: they are written synchronously, "
                        + "their versions checked at each save.", "Connect through the gateway to write them "
                                + "asynchronously; nothing in the application changes."));
        warnings.forEach(warning -> LOG.warn(warning));
        return new SemanticGraphRepositories(this.dataSource, synchronous(this.model), this.database, this.schema,
                this.uses, this.deadLetters, this.aggregateClasses, this.schemaGeneration, this.expectations,
                this.attempts, this.deadline, this.guarded, this.tombstoneRule, reached, warnings);
    }

    /** @return the model with every concept's writes synchronous, as the database itself writes them (ADR-53) */
    private static SemanticModel synchronous(final SemanticModel model) {
        return new SemanticModel(model.namespace(), model.prefix(), model.concepts().stream().map(concept -> concept
                .asynchronousWrites() ? new Concept(concept.name(), concept.javaType(), concept.kind(), concept.label(),
                        concept.definition(), concept.broader(), concept.identity(), concept.attributes(),
                        concept.relations(), concept.rules(), false, concept.version(), concept.appendOnly())
                        : concept).toList(), model.events());
    }

    /** @return which connection the data source reaches, as {@link #connection(String)} told; the gateway until then */
    public ConnectionKind connectionKind() {
        return this.connection;
    }

    /** @return the warnings of the start on this connection, each with its code */
    public List<String> warnings() {
        return this.warnings;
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
                table, this.aggregateClasses, this.schemaGeneration, this.expectations, this.attempts, this.deadline,
                this.guarded, this.tombstoneRule, this.connection,
                this.warnings);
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
                this.deadLetters, this.aggregateClasses, generation, this.expectations, this.attempts, this.deadline,
                this.guarded, this.tombstoneRule, this.connection,
                this.warnings);
    }

    /**
     * Gives every asynchronous transaction these repositories send a deadline: a transaction the gateway has not
     * started to apply by then is never applied, and its outcome is refused with {@code E-SGR-SPR-17}
     * (give-an-asynchronous-save-a-deadline). A Spring Boot application passes {@code semantic-graph.async.deadline}.
     *
     * @param deadline how long the gateway may take, from when it took the transaction; 30 s by default
     * @return repositories that share these ones' state and write the deadline
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    public SemanticGraphRepositories deadline(final Duration deadline) {
        if (deadline == null || deadline.toMillis() < 1) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-18", "The deadline " + deadline + " of "
                    + "asynchronous transactions is not at least a millisecond.", "Give the deadline as a positive "
                            + "duration, such as semantic-graph.async.deadline=30s."));
        }
        return new SemanticGraphRepositories(this.dataSource, this.model, this.database, this.schema, this.uses,
                this.deadLetters, this.aggregateClasses, this.schemaGeneration, this.expectations, this.attempts,
                deadline, this.guarded, this.tombstoneRule, this.connection,
                this.warnings);
    }

    /** @return the deadline of the asynchronous transactions these repositories send */
    public Duration deadline() {
        return this.deadline;
    }

    /** The attempts of one base key: how many were sent, and whether the last one's outcome was read refused. */
    static final class Attempt {
        private int sent = 1;
        private boolean refused;
    }

    /**
     * The key to send a transaction under: the base key, or after a refusal of its last attempt was read, the next
     * retry key, so that the gateway takes the new transaction instead of answering it as a resend of the refused one;
     * a resend after a lost answer, with no refusal read, keeps the key (D4 of give-an-asynchronous-save-a-deadline).
     *
     * @param base the key {@code <concept>:<identity>:<version>}
     * @return the key of this attempt
     */
    // [impl -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    String keyToSend(final String base) {
        synchronized (this.attempts) {
            final Attempt attempt = this.attempts.get(base);
            if (attempt == null) {
                return base;
            }
            if (attempt.refused) {
                attempt.sent++;
                attempt.refused = false;
            }
            return attemptKey(base, attempt.sent);
        }
    }

    /**
     * @param base the key {@code <concept>:<identity>:<version>}
     * @return the key of its last attempt sent
     */
    String lastKey(final String base) {
        synchronized (this.attempts) {
            final Attempt attempt = this.attempts.get(base);
            return attempt == null ? base : attemptKey(base, attempt.sent);
        }
    }

    private void readRefused(final String key) {
        final String[] parts = key.split(":");
        if (parts.length < 3 || parts.length > 4) {
            return;
        }
        final String base = parts[0] + ":" + parts[1] + ":" + parts[2];
        final int number;
        try {
            number = parts.length == 4 ? Integer.parseInt(parts[3]) : 1;
        } catch (final NumberFormatException notARetry) {
            return;
        }
        synchronized (this.attempts) {
            final Attempt attempt = this.attempts.computeIfAbsent(base, any -> new Attempt());
            if (attempt.sent == number) {
                attempt.refused = true;
            }
        }
    }

    private static String attemptKey(final String base, final int attempt) {
        return attempt == 1 ? base : base + ":" + attempt;
    }

    /**
     * When a delete leaves a tombstone instead of removing the row (keep-a-deleted-aggregate-as-a-tombstone, D4).
     *
     * @param previousGeneration the schema generation of the release before the client's; empty when none runs
     * @param switched           the application's own choice, once it knows no instance of an earlier release runs
     */
    record TombstoneRule(java.util.OptionalInt previousGeneration, Optional<Boolean> switched) {
    }

    /**
     * Lets deletes leave tombstones, or remove rows, regardless of the release before the client's: an application
     * switches them on once its rollout finished and no instance of a release without the mark runs, since such an
     * instance would read a tombstone as a live aggregate (D4).
     *
     * @param tombstones whether deletes leave tombstones
     * @return repositories that share these ones' state and delete so
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    public SemanticGraphRepositories tombstones(final boolean tombstones) {
        return new SemanticGraphRepositories(this.dataSource, this.model, this.database, this.schema, this.uses,
                this.deadLetters, this.aggregateClasses, this.schemaGeneration, this.expectations, this.attempts,
                this.deadline, this.guarded, new TombstoneRule(this.tombstoneRule.previousGeneration(), Optional.of(
                        tombstones)), this.connection,
                this.warnings);
    }

    /**
     * @return whether a delete of an aggregate whose table keeps tombstones leaves one: the schema these repositories
     *         write has the mark, and the application switched them on, or the release before the client's has the
     *         mark too, so every instance that may run leaves tombstones out of its reads
     */
    public boolean leavesTombstones() {
        return this.schemaGeneration >= SqlDatabase.TOMBSTONES_GENERATION && this.tombstoneRule.switched().orElseGet(
                () -> this.tombstoneRule.previousGeneration().orElse(SqlDatabase.TOMBSTONES_GENERATION)
                        >= SqlDatabase.TOMBSTONES_GENERATION);
    }

    /** @return the schema generation of the tables these repositories write */
    int schemaGenerationOfTheTables() {
        return this.schemaGeneration;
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
        final SaveOutcome outcome = ask(key, Duration.ZERO);
        if (outcome.state() == SaveOutcome.State.REFUSED) {
            readRefused(key);
        }
        return outcome;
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
        final SaveOutcome outcome = waitFor(key, timeout);
        if (outcome.state() == SaveOutcome.State.REFUSED) {
            readRefused(key);
        }
        return outcome;
    }

    /**
     * Waits for the outcome of the asynchronous transaction with an idempotency key until its deadline passed and the
     * gateway had 5 seconds more to reach it: applied, unchanged, or refused, and pending only when the gateway's apply
     * is behind by more than that.
     *
     * @param key the key
     * @return its outcome
     */
    public SaveOutcome awaitOutcome(final String key) {
        return awaitOutcome(key, this.deadline.plus(LONGEST_WAIT));
    }

    private SaveOutcome waitFor(final String key, final Duration timeout) {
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
     * @param exception what the database or the gateway answered to a synchronous write or its commit
     * @param committing whether the failure came at the commit
     * @param saved     the aggregate and version the write saved, such as {@code Account MT-01 at version 3}
     * @return {@code E-SGR-SPR-16} when the answer leaves open whether the write took effect: the connection was lost,
     *         or the commit was cancelled or timed out, so the gateway may still apply it
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    static Optional<SemanticGraphException> unknownOutcome(final SQLException exception, final boolean committing,
            final String saved) {
        final String sqlState = exception.getSQLState() == null ? "" : exception.getSQLState();
        final boolean lost = sqlState.startsWith("08") || exception instanceof java.sql.SQLRecoverableException;
        final boolean cut = committing && (CANCELLED.equals(sqlState)
                || exception instanceof java.sql.SQLTimeoutException);
        if (!lost && !cut) {
            return Optional.empty();
        }
        return Optional.of(new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-16", "Whether saving the " + saved
                + " took effect is unknown: " + (lost ? "the connection was lost" : "the commit was cancelled")
                + " before the database answered (SQLSTATE " + sqlState + "), and the gateway may still apply it.",
                "Find the aggregate again before saving it: save the change on the version you find; never send the "
                        + "same save again unread."), exception));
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

    // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    static SemanticGraphException appendOnly(final String what) {
        return appendOnly(what, null);
    }

    static SemanticGraphException appendOnly(final String what, final Throwable cause) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-20", what, "Never change or delete an append-only "
                + "aggregate, and never give two of them the same identity: record a new aggregate that names the one "
                + "it corrects."), cause);
    }

    static SemanticGraphException refusal(final String key, final String sqlState, final String message) {
        if (APPEND_ONLY_SQLSTATE.equals(sqlState)) {
            return appendOnly("The gateway refused the transaction " + key + " when it applied it, and applied none of "
                    + "its writes: it changed or deleted an append-only aggregate (SQLSTATE " + sqlState + ").");
        }
        if (DELETED_SQLSTATE.equals(sqlState)) {
            return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-19", "The gateway refused the transaction "
                    + key + " when it applied it, and applied none of its writes: one of its aggregates was deleted "
                    + "meanwhile, or its identity is that of a deleted aggregate (SQLSTATE " + sqlState + ").",
                    "Do not save the deleted aggregate again: find what is stored, and give a new aggregate a new "
                            + "identity."));
        }
        if (GatewayAnswers.deadlinePassed(sqlState, message)) {
            return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-17", "The gateway did not apply the "
                    + "transaction " + key + ": its deadline passed before the gateway started to apply it, and none "
                    + "of its writes took effect.", "Find the aggregates again and save them again, which these "
                            + "repositories send under a new key; or give asynchronous transactions a longer deadline "
                            + "(semantic-graph.async.deadline)."));
        }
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
        final List<String> unguarded = new ArrayList<>();
        for (final Concept concept : this.model.concepts()) {
            // An append-only aggregate needs no guard: its trigger refuses every change (ADR-43).
            if (concept.kind() == ConceptKind.AGGREGATE && concept.asynchronousWrites() && !concept.appendOnly()) {
                if (this.schemaGeneration >= SqlDatabase.GUARDS_GENERATION) {
                    if (!hasGuard(concept.name())) {
                        unguarded.add(Names.table(concept));
                    }
                } else {
                    this.database.aggregateStatements(this.model, concept.name(), this.schema, leftOut(concept),
                            this.schemaGeneration).guard()
                            .ifPresent(guard -> guard(concept.name(), guard));
                }
            }
        }
        if (!unguarded.isEmpty()) {
            throw unguarded(unguarded);
        }
        return this;
    }

    /**
     * Checks, once for these repositories, that the migration gave an aggregate's table its version guard; from the
     * schema generation that creates the guards in the migration, the repositories send no DDL (ADR-36).
     *
     * @param concept the aggregate
     * @return whether its table has the guard this library writes
     */
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    private boolean hasGuard(final String concept) {
        if (this.guarded.contains(concept)) {
            return true;
        }
        final Optional<String> check = this.database.versionGuardCheck(this.model, concept, this.schema,
                this.schemaGeneration);
        if (check.isEmpty()) {
            return true;
        }
        try (Connection connection = this.dataSource.getConnection(); Statement statement = connection.createStatement();
                ResultSet answer = statement.executeQuery(check.get())) {
            final boolean guarded = answer.next() && answer.getBoolean(1);
            if (guarded) {
                this.guarded.add(concept);
            }
            return guarded;
        } catch (final SQLException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-9", "Checking the version guard of the table of "
                    + "the " + concept + " failed: " + exception.getMessage() + ".", "Run the generated migrations "
                            + "before the application starts, and let the application's login read the catalog."),
                    exception);
        }
    }

    private static SemanticGraphException unguarded(final List<String> tables) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-24", "The tables " + tables + " have no version "
                + "guard of this library's version, so a stale asynchronous save would be lost unnoticed; the "
                + "repositories create no guard themselves.", "Run the generated migration of this library's version "
                        + "(V<n>__semantic_graph_<major>_<minor>.sql) through Flyway before the application starts; "
                        + "rebuild the client so its build writes that migration when the library changed."));
    }

    /**
     * Gives an aggregate's table its version guard, once for these repositories; the statement changes nothing when
     * the guard is there already, also when another client created it.
     *
     * @param concept the aggregate
     * @param guard   its version guard
     */
    void guard(final String concept, final String guard) {
        if (this.schemaGeneration >= SqlDatabase.GUARDS_GENERATION) {
            if (!hasGuard(concept)) {
                throw unguarded(List.of(Names.table(this.model.requireConcept(concept))));
            }
            return;
        }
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
