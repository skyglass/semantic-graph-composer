package net.skycomposer.semanticgraph.spring;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Collections;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.RecordedAt;
import net.skycomposer.semanticgraph.annotation.RegisteredEvents;
import net.skycomposer.semanticgraph.annotation.Relation;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Enumerations;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Column;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Link;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;
import tools.jackson.databind.json.JsonMapper;

/**
 * Saves, finds, and deletes the instances of one aggregate through the application's data source, without an ORM.
 *
 * <p>A save writes the version it loaded plus one. A save of an aggregate with synchronous writes changes the row only
 * at the loaded version and is refused when another instance changed it ({@code E-SGR-SPR-2}). A save of an aggregate
 * with asynchronous writes is marked for SQL Gateway Composer, its transaction with the idempotency key
 * {@code <Aggregate>:<identity>:<version>}, so a resend after a lost answer takes effect once (ADR-35); the table's
 * version guard refuses a stale one when the gateway applies it, and {@link SemanticGraphRepositories#outcome(String)}
 * answers it with {@code E-SGR-SPR-7}. A save joins the
 * Spring transaction of its data source when there is one, where the first save of an aggregate with asynchronous
 * writes gives the key, and a save of an aggregate with the other write mode is refused ({@code E-SGR-SPR-3});
 * otherwise it is a transaction of its own.
 *
 * @param <T> the aggregate's class
 * @param <I> the class of its identity
 */
public final class SemanticGraphRepository<T, I> {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SemanticGraphRepositories repositories;
    private final Class<T> type;
    private final Concept concept;
    private final AggregateStatements statements;
    private final Map<String, Field> fields;
    private final Optional<Field> registeredEvents;

    SemanticGraphRepository(final SemanticGraphRepositories repositories, final Class<T> type) {
        this.repositories = repositories;
        this.type = type;
        this.concept = concept(repositories, type);
        if (this.concept.asynchronousWrites() && this.concept.versionAttribute().isEmpty()
                && !this.concept.appendOnly()) {
            // A model released before ADR-35 can have one; its save would send only an UPDATE and lose its first save.
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-14", "The " + this.concept.name() + " has "
                    + "asynchronous writes but no version, so its first save would insert nothing and its idempotency "
                    + "key would name no version (ADR-35).", "Give the aggregate a version (an attribute with the kind "
                            + "aggregate version in model.md) and release the model again; until then save it "
                            + "with a client of a release that has the version."));
        }
        this.statements = repositories.database().aggregateStatements(repositories.model(), this.concept.name(),
                repositories.schema(), repositories.leftOut(this.concept), repositories.schemaGenerationOfTheTables());
        if (!this.statements.unmapped().isEmpty()) {
            throw unmappable("its relationships " + this.statements.unmapped()
                    + " to value objects, which the repository does not save yet");
        }
        this.fields = fields(type);
        this.registeredEvents = registeredEvents(type);
        for (final Column column : this.statements.columns()) {
            if (!this.fields.containsKey(column.member())) {
                throw unmappable("no field for " + column.member());
            }
        }
        for (final Link link : this.statements.links()) {
            if (!this.fields.containsKey(link.relation())) {
                throw unmappable("no field for " + link.relation());
            }
        }
        this.statements.guard().ifPresent(guard -> repositories.guard(this.concept.name(), guard));
    }

    /**
     * Saves the aggregate: inserts it at version 1, or changes it from the version it was loaded at to the next.
     *
     * @param aggregate the aggregate
     * @return the aggregate, its version the saved one once the transaction committed
     */
    // [impl -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    public T save(final T aggregate) {
        refuseValuesOutsideTheirEnumerations(aggregate);
        final Object identity = identity(aggregate);
        final long loaded = loadedVersion(aggregate);
        final long next = loaded + 1;
        write(next, identity, connection -> {
            final List<Object> values = new ArrayList<>();
            for (final Column column : this.statements.columns()) {
                values.add(this.statements.version().filter(column.name()::equals).isPresent() ? (Object) next
                        : columnValue(aggregate, column));
            }
            final boolean inserted;
            // An append-only aggregate is only ever inserted: a second save meets its stored row (ADR-43).
            if (this.concept.appendOnly() || this.statements.version().isPresent() && loaded == 0) {
                execute(connection, this.statements.insert(), values);
                inserted = true;
            } else {
                final List<Object> changed = new ArrayList<>(values.subList(1, values.size()));
                changed.add(identity);
                if (this.statements.advance().isEmpty()) {
                    this.statements.version().ifPresent(version -> changed.add(loaded));
                }
                final int rows = execute(connection, this.statements.update(), changed);
                if (rows == 0 && !this.concept.asynchronousWrites()) {
                    if (this.statements.version().isPresent()) {
                        throw changedByAnother(identity, loaded);
                    }
                    execute(connection, this.statements.insert(), values);
                }
                inserted = false;
            }
            for (final Link link : this.statements.links()) {
                if (!inserted) {
                    execute(connection, link.deleteAll(), List.of(identity));
                }
                for (final Object target : targets(aggregate, link.relation())) {
                    execute(connection, link.insert(), List.of(identity, target));
                }
            }
            recordEvents(connection, aggregate, identity, next);
        });
        afterCommit(() -> {
            setVersion(aggregate, next);
            registered(aggregate).clear();
        });
        return aggregate;
    }

    /**
     * Deletes the aggregate with its links, at the version it was loaded at, at the time of its closing event: the
     * {@code @RecordedAt} time of the last event it registered. An aggregate with asynchronous writes that registered
     * none needs {@link #delete(Object, Instant)}.
     *
     * @param aggregate the aggregate
     */
    public void delete(final T aggregate) {
        delete(aggregate, null);
    }

    /**
     * Deletes the aggregate with its links, at the version it was loaded at, at the time the application chose once
     * for this business operation, so that a resend after a lost answer is the same transaction (ADR-35). The time
     * is the tombstone's {@code deleted_at}; the library never reads the clock itself.
     *
     * @param aggregate the aggregate
     * @param at        when it was deleted; {@code null} takes the time of its closing event
     */
    // [impl -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    public void delete(final T aggregate, final Instant at) {
        final Object identity = identity(aggregate);
        if (this.concept.appendOnly()) {
            // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
            throw SemanticGraphRepositories.appendOnly("The " + this.concept.name() + " " + identity + " is "
                    + "append-only, so it is never deleted; nothing was sent.");
        }
        final Instant deletedAt = at != null ? at : closingTime(aggregate);
        if (deletedAt == null && this.concept.asynchronousWrites()) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-23", "The deletion of the "
                    + this.concept.name() + " " + identity + " has no time: it has asynchronous writes, registered no "
                    + "closing event, and named no time; nothing was sent.", "Register a closing event whose "
                            + "@RecordedAt field holds the time, or call delete(aggregate, at) with a time chosen once "
                            + "per business operation, so that a resend repeats it."));
        }
        final long loaded = loadedVersion(aggregate);
        final long next = loaded + 1;
        write(next, identity, connection -> {
            for (final Link link : this.statements.links()) {
                execute(connection, link.deleteAll(), List.of(identity));
            }
            if (this.statements.tombstone().isPresent() && this.repositories.leavesTombstones()) {
                // The row stays as a tombstone at the next version, which the version guard checks; it then refuses
                // every later write of it (keep-a-deleted-aggregate-as-a-tombstone).
                execute(connection, this.statements.tombstone().get(), List.of(next, deletedAt, identity));
            } else {
                deleteTheRow(connection, identity, loaded, next);
            }
            // The closing event is recorded at the version the deletion advances to.
            recordEvents(connection, aggregate, identity, next);
        });
        afterCommit(() -> registered(aggregate).clear());
    }

    /** @return the {@code @RecordedAt} time of the last event the aggregate registered; null when it registered none */
    private Instant closingTime(final T aggregate) {
        final List<Object> events = registered(aggregate);
        return events.isEmpty() ? null : recordedAt(events.getLast());
    }

    private void deleteTheRow(final Connection connection, final Object identity, final long loaded, final long next)
            throws SQLException {
        final List<Object> values = new ArrayList<>(List.of(identity));
        if (this.statements.advance().isPresent()) {
            // The version guard checks the delete through the version it writes first (ADR-35).
            execute(connection, this.statements.advance().get(), List.of(next, identity));
            values.add(next);
        } else {
            this.statements.version().ifPresent(version -> values.add(loaded));
        }
        if (execute(connection, this.statements.delete(), values) == 0 && !this.concept.asynchronousWrites()
                && this.statements.version().isPresent()) {
            throw changedByAnother(identity, loaded);
        }
    }

    /**
     * Writes the events the aggregate registered for this change into its event table, in the change's transaction:
     * the version the change writes, each event's sequence in it, the client's recording time from the event's
     * {@code @RecordedAt} field, and the login the client connected with, since the gateway applies an asynchronous
     * write with its own.
     */
    // [impl -> dsn~events-recorded-with-their-change~1]
    private void recordEvents(final Connection connection, final T aggregate, final Object identity, final long version)
            throws SQLException {
        final List<Object> events = registered(aggregate);
        if (events.isEmpty() || !this.repositories.recordsEvents()) {
            return;
        }
        final String login = connection.getMetaData().getUserName();
        int sequence = 0;
        for (final Object event : events) {
            final EventType type = eventType(event);
            sequence++;
            execute(connection, this.statements.recordEvent().orElseThrow(), List.of(identity, version, sequence,
                    type.name(), type.version(), recordedAt(event), login, JSON.writeValueAsString(payload(event))));
        }
    }

    private List<Object> registered(final T aggregate) {
        if (this.registeredEvents.isEmpty()) {
            return new ArrayList<>();
        }
        @SuppressWarnings("unchecked")
        final List<Object> events = (List<Object>) get(aggregate, this.registeredEvents.get());
        return events == null ? new ArrayList<>() : events;
    }

    private EventType eventType(final Object event) {
        final String name = event.getClass().getName();
        return this.repositories.model().eventsOf(this.concept.name()).stream().filter(type -> name.equals(
                type.javaType())).findFirst().orElseThrow(() -> new SemanticGraphException(ErrorMessage.of(
                        "E-SGR-SPR-10", "The " + this.concept.name() + " registered the event " + name + ", which is "
                                + "no domain event of the " + this.concept.name() + " in the semantic model.",
                        "Annotate the event with @DomainEvent(aggregate = ...) naming this aggregate, and register "
                                + "it only on that aggregate.")));
    }

    private static Instant recordedAt(final Object event) {
        Object value = null;
        if (event.getClass().isRecord()) {
            for (final RecordComponent component : event.getClass().getRecordComponents()) {
                if (component.isAnnotationPresent(RecordedAt.class)) {
                    value = componentValue(event, component);
                }
            }
        } else {
            for (final Field field : event.getClass().getDeclaredFields()) {
                if (field.isAnnotationPresent(RecordedAt.class)) {
                    value = get(event, field);
                }
            }
        }
        if (value instanceof final Instant instant) {
            return instant;
        }
        throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-11", "The event " + event.getClass().getName()
                + " has no recording time: " + (value == null ? "no field annotated with @RecordedAt holds one"
                        : "its @RecordedAt field holds no Instant") + ".", "Annotate the event's time field (an "
                                + "Instant) with @RecordedAt and set it once per business operation, so that a resend "
                                + "repeats it."));
    }

    private static Map<String, Object> payload(final Object event) {
        final Map<String, Object> payload = new LinkedHashMap<>();
        if (event.getClass().isRecord()) {
            for (final RecordComponent component : event.getClass().getRecordComponents()) {
                payload.put(component.getName(), jsonValue(componentValue(event, component)));
            }
        } else {
            for (final Field field : event.getClass().getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    payload.put(field.getName(), jsonValue(get(event, field)));
                }
            }
        }
        return payload;
    }

    private static Object jsonValue(final Object value) {
        return value instanceof Number || value instanceof Boolean || value instanceof String || value == null
                || value instanceof Map ? value : value.toString();
    }

    private static Object componentValue(final Object record, final RecordComponent component) {
        try {
            final java.lang.reflect.Method accessor = component.getAccessor();
            accessor.setAccessible(true);
            return accessor.invoke(record);
        } catch (final ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Optional<Field> registeredEvents(final Class<?> type) {
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (final Field field : current.getDeclaredFields()) {
                if (field.isAnnotationPresent(RegisteredEvents.class)) {
                    return Optional.of(field);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * @param saved an aggregate whose save committed
     * @return the idempotency key its save gave its transaction when it was the transaction's first save, which
     *         {@link SemanticGraphRepositories#outcome(String)} answers for
     */
    public String idempotencyKey(final T saved) {
        return this.repositories.lastKey(WriteMarker.idempotencyKey(this.concept.name(), identity(saved),
                this.concept.appendOnly() ? 1 : loadedVersion(saved)));
    }

    /**
     * @param identity an identity
     * @return the aggregate with it; a read in the session of an asynchronous save waits for its apply
     */
    public Optional<T> findById(final I identity) {
        final DataSource dataSource = this.repositories.dataSource();
        final Connection connection = DataSourceUtils.getConnection(dataSource);
        try {
            final T aggregate;
            try (PreparedStatement select = connection.prepareStatement(this.statements.select())) {
                bind(select, 1, identity);
                try (ResultSet row = select.executeQuery()) {
                    if (!row.next()) {
                        return Optional.empty();
                    }
                    aggregate = instance(this.type);
                    for (int index = 0; index < this.statements.columns().size(); index++) {
                        load(aggregate, this.statements.columns().get(index), row.getObject(index + 1));
                    }
                }
            }
            for (final Link link : this.statements.links()) {
                final List<Object> targets = new ArrayList<>();
                try (PreparedStatement select = connection.prepareStatement(link.select())) {
                    bind(select, 1, identity);
                    try (ResultSet rows = select.executeQuery()) {
                        while (rows.next()) {
                            targets.add(rows.getObject(1));
                        }
                    }
                }
                loadLinks(aggregate, link.relation(), targets);
            }
            return Optional.of(aggregate);
        } catch (final SQLException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-5", "Finding the " + this.concept.name() + " "
                    + identity + " failed: " + exception.getMessage(), "Check the connection to the gateway and that "
                            + "the schema has the tables of the semantic model."), exception);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    private interface Writes {
        void run(Connection connection) throws SQLException;
    }

    /** The write mode and key of the Spring transaction that saves aggregates. */
    private static final class WriteTransaction {
        private String first;
        /** The first aggregate the transaction saved and the version it saves, for an unknown outcome. */
        private String saved;
        private boolean asynchronous;
        private boolean keyed;
        /** Whether each statement of the transaction must change a row, in order, for its outcome. */
        private final List<Boolean> expected = Collections.synchronizedList(new ArrayList<>());
    }

    private record WriteTransactionKey(DataSource dataSource) {
    }

    private void write(final long version, final Object identity, final Writes writes) {
        final DataSource dataSource = this.repositories.dataSource();
        final boolean joined = TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive();
        final WriteTransaction transaction = joined ? joined(dataSource) : new WriteTransaction();
        if (transaction.first == null) {
            transaction.first = this.concept.name();
            transaction.saved = this.concept.name() + " " + identity + " at version " + version;
            transaction.asynchronous = this.concept.asynchronousWrites();
        } else if (transaction.asynchronous != this.concept.asynchronousWrites()) {
            // [impl -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-3", "The transaction saves the "
                    + transaction.first + ", which has " + mode(transaction.asynchronous) + " writes, and then the "
                    + this.concept.name() + ", which has " + mode(this.concept.asynchronousWrites()) + " writes.",
                    "Save aggregates with asynchronous writes and aggregates without them in separate transactions: "
                            + "the gateway writes a transaction one way only."));
        }
        final Optional<String> key = this.concept.asynchronousWrites() && !transaction.keyed
                ? Optional.of(this.repositories.keyToSend(WriteMarker.idempotencyKey(this.concept.name(), identity,
                        version))) : Optional.empty();
        final Connection connection = DataSourceUtils.getConnection(dataSource);
        final Marking marking = new Marking(key, transaction.expected, mayChangeNoRow(),
                Optional.of(this.repositories.deadline()));
        boolean committing = false;
        key.ifPresent(first -> this.repositories.expect(first, transaction.expected));
        try {
            if (joined) {
                writes.run(new MarkedConnection(connection, marking).connection());
            } else {
                final boolean autoCommit = connection.getAutoCommit();
                connection.setAutoCommit(false);
                try {
                    writes.run(new MarkedConnection(connection, marking).connection());
                    committing = true;
                    connection.commit();
                } catch (final SQLException | RuntimeException failure) {
                    quietly(failure, connection::rollback);
                    throw failure;
                } finally {
                    if (!connection.isClosed()) {
                        connection.setAutoCommit(autoCommit);
                    }
                }
            }
            transaction.keyed |= key.isPresent();
        } catch (final SQLException exception) {
            // The gateway refuses a different transaction under a used key at COMMIT (GH-38); inside an application's
            // transaction, SemanticGraphTransactionManager maps it.
            final Optional<SemanticGraphException> keyInUse = SemanticGraphRepositories
                    .differentTransactionUnderAUsedKey(exception);
            if (keyInUse.isPresent()) {
                throw keyInUse.get();
            }
            final String sqlState = sqlState(exception);
            if (this.concept.appendOnly() && (SemanticGraphRepositories.DUPLICATE_KEY_SQLSTATE.equals(sqlState)
                    || SemanticGraphRepositories.APPEND_ONLY_SQLSTATE.equals(sqlState))) {
                // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
                throw SemanticGraphRepositories.appendOnly("The " + this.concept.name() + " " + identity
                        + " is append-only and already stored, so the database refused the save (SQLSTATE " + sqlState
                        + ") and none of the transaction took effect.", exception);
            }
            if (!this.concept.asynchronousWrites()) {
                final Optional<SemanticGraphException> unknown = SemanticGraphRepositories.unknownOutcome(exception,
                        committing, transaction.saved);
                if (unknown.isPresent()) {
                    throw unknown.get();
                }
            }
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-5", "Saving the " + this.concept.name() + " "
                    + identity + " failed: " + exception.getMessage(), "Check the connection to the gateway; an "
                            + "aggregate with asynchronous writes can be saved again with the same version, and the "
                            + "gateway applies it once."), exception);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    private interface Step {
        void run() throws SQLException;
    }

    /** Runs a cleanup after a failure, which stays the failure reported: a lost connection fails the cleanup too. */
    private static void quietly(final Throwable failure, final Step cleanup) {
        try {
            cleanup.run();
        } catch (final SQLException cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    /**
     * @param dataSource the data source of the transaction that commits
     * @return the first aggregate a synchronous save of the transaction bound to the current thread saved, with its
     *         version, such as {@code Account MT-01 at version 3}; empty when no repository saved synchronously in it
     */
    static Optional<String> savedSynchronouslyIn(final DataSource dataSource) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return Optional.empty();
        }
        return TransactionSynchronizationManager.getResource(new WriteTransactionKey(dataSource))
                instanceof final WriteTransaction transaction && !transaction.asynchronous
                        ? Optional.ofNullable(transaction.saved) : Optional.empty();
    }

    private static WriteTransaction joined(final DataSource dataSource) {
        final WriteTransactionKey key = new WriteTransactionKey(dataSource);
        final Object bound = TransactionSynchronizationManager.getResource(key);
        if (bound instanceof final WriteTransaction transaction) {
            return transaction;
        }
        final WriteTransaction transaction = new WriteTransaction();
        TransactionSynchronizationManager.bindResource(key, transaction);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(final int status) {
                TransactionSynchronizationManager.unbindResourceIfPossible(key);
            }
        });
        return transaction;
    }

    private static void afterCommit(final Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static String mode(final boolean asynchronous) {
        return asynchronous ? "asynchronous" : "synchronous";
    }

    /** The statements of a save that may change no row: clearing a relationship's links. */
    private Set<String> mayChangeNoRow() {
        final Set<String> any = new HashSet<>();
        for (final Link link : this.statements.links()) {
            any.add(link.deleteAll());
        }
        return any;
    }

    /**
     * The marker of the next write: the key on the transaction's first, the plain marker on the later ones; it also
     * records whether each statement must change a row, which the outcome checks (refuse-a-save-that-changes-no-row).
     */
    static final class Marking {
        private Optional<String> key;
        private final List<Boolean> expected;
        private final Set<String> mayChangeNoRow;
        private final Optional<Duration> deadline;

        Marking(final Optional<String> key) {
            this(key, new ArrayList<>(), Set.of(), Optional.empty());
        }

        Marking(final Optional<String> key, final List<Boolean> expected, final Set<String> mayChangeNoRow,
                final Optional<Duration> deadline) {
            this.key = key;
            this.expected = expected;
            this.mayChangeNoRow = mayChangeNoRow;
            this.deadline = deadline;
        }

        /** @return the marker of the next write: the key and the deadline, which covers the whole transaction, first */
        String next() {
            final String marker = WriteMarker.asynchronous(this.key, this.key.isPresent() ? this.deadline
                    : Optional.empty());
            this.key = Optional.empty();
            return marker;
        }

        String next(final String sql) {
            this.expected.add(!this.mayChangeNoRow.contains(sql));
            return next() + sql;
        }
    }

    /** Hands out the connection, prefixing each statement of an aggregate with asynchronous writes. */
    private final class MarkedConnection {
        private final Connection connection;
        private final Marking marking;

        MarkedConnection(final Connection connection, final Marking marking) {
            this.connection = connection;
            this.marking = marking;
        }

        Connection connection() {
            return (Connection) java.lang.reflect.Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[] { Connection.class }, (proxy, method, arguments) -> {
                        if ("prepareStatement".equals(method.getName()) && arguments.length == 1
                                && SemanticGraphRepository.this.concept.asynchronousWrites()) {
                            return this.connection.prepareStatement(this.marking.next((String) arguments[0]));
                        }
                        try {
                            return method.invoke(this.connection, arguments);
                        } catch (final InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                    });
        }
    }

    private static int execute(final Connection connection, final String sql, final List<Object> values)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.size(); index++) {
                bind(statement, index + 1, values.get(index));
            }
            return statement.executeUpdate();
        }
    }

    private static void bind(final PreparedStatement statement, final int index, final Object value)
            throws SQLException {
        // Every value is bound as text without a type, which PostgreSQL infers from the statement: the gateway logs
        // the parameters of an asynchronous write only in text format (E-PG-10).
        switch (value) {
            case null -> statement.setNull(index, Types.NULL);
            case final String text -> statement.setString(index, text);
            case final Instant instant -> statement.setObject(index, OffsetDateTime.ofInstant(instant, ZoneOffset.UTC)
                    .toString(), Types.OTHER);
            case final Map<?, ?> map -> statement.setObject(index, JSON.writeValueAsString(map), Types.OTHER);
            case final Enum<?> constant -> statement.setString(index, constant.name());
            default -> statement.setObject(index, value.toString(), Types.OTHER);
        }
    }

    /** Refuses a value that its attribute does not allow, before any statement is sent (ADR-44). */
    // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
    private void refuseValuesOutsideTheirEnumerations(final T aggregate) {
        for (final net.skycomposer.semanticgraph.model.Attribute attribute : this.concept.attributes()) {
            final Field field = this.fields.get(attribute.name());
            if (!attribute.enumerated() || field == null) {
                continue;
            }
            final Object value = get(aggregate, field);
            if (!Enumerations.allows(attribute, value)) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-22", "The " + this.concept.name() + " "
                        + identity(aggregate) + " has the value '" + value + "' in " + this.concept.name() + "."
                        + attribute.name() + ", which allows only " + String.join(", ", attribute.values()) + ".",
                        "Set " + attribute.name() + " to one of " + String.join(", ", attribute.values())
                                + ", or add the value to the attribute's allowed values in a new version of the "
                                + "semantic model."));
            }
        }
    }

    private Object columnValue(final T aggregate, final Column column) {
        final Object value = get(aggregate, this.fields.get(column.member()));
        return column.reference() && value != null ? identityOf(value) : value;
    }

    private Collection<Object> targets(final T aggregate, final String relation) {
        final Object value = get(aggregate, this.fields.get(relation));
        final List<Object> targets = new ArrayList<>();
        if (value instanceof final Collection<?> collection) {
            for (final Object target : collection) {
                targets.add(identityOf(target));
            }
        }
        return targets;
    }

    private void load(final T aggregate, final Column column, final Object value) {
        final Field field = this.fields.get(column.member());
        if (value == null) {
            return;
        }
        set(aggregate, field, column.reference() ? reference(field.getType(), value) : converted(field.getType(),
                value));
    }

    private void loadLinks(final T aggregate, final String relation, final List<Object> targets) {
        final Field field = this.fields.get(relation);
        final Class<?> element = field.getGenericType() instanceof final ParameterizedType generic
                && generic.getActualTypeArguments()[0] instanceof final Class<?> argument ? argument : Object.class;
        final Collection<Object> loaded = Set.class.isAssignableFrom(field.getType()) ? new LinkedHashSet<>()
                : new ArrayList<>();
        for (final Object target : targets) {
            loaded.add(reference(element, target));
        }
        set(aggregate, field, loaded);
    }

    /** @return an instance of the referenced aggregate with only its identity */
    private Object reference(final Class<?> declared, final Object identity) {
        final Class<?> concrete = this.repositories.concrete(declared).orElseThrow(() -> unmappable("no concrete "
                + "class of " + declared.getName() + "; give it to SemanticGraphRepositories"));
        final Object reference = instance(concrete);
        for (final Field field : fields(concrete).values()) {
            if (field.isAnnotationPresent(Identity.class)) {
                set(reference, field, converted(field.getType(), identity));
            }
        }
        return reference;
    }

    private static Object converted(final Class<?> type, final Object value) {
        if (type.isInstance(value)) {
            return value;
        }
        if (type == Instant.class) {
            return value instanceof final Timestamp timestamp ? timestamp.toInstant()
                    : ((OffsetDateTime) value).toInstant();
        }
        if (type == LocalDate.class && value instanceof final java.sql.Date date) {
            return date.toLocalDate();
        }
        if (type == UUID.class) {
            return UUID.fromString(value.toString());
        }
        if (type == String.class) {
            return value.toString();
        }
        if (type == BigDecimal.class) {
            return new BigDecimal(value.toString());
        }
        if (Map.class.isAssignableFrom(type)) {
            return JSON.readValue(value.toString(), Map.class);
        }
        if (value instanceof final Number number) {
            if (type == long.class || type == Long.class) {
                return number.longValue();
            }
            if (type == int.class || type == Integer.class) {
                return number.intValue();
            }
            if (type == double.class || type == Double.class) {
                return number.doubleValue();
            }
        }
        if (type.isEnum()) {
            return enumConstant(type, value.toString());
        }
        return value;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Object enumConstant(final Class<?> type, final String name) {
        return Enum.valueOf((Class) type, name);
    }

    private Object identity(final T aggregate) {
        final Object identity = get(aggregate, this.fields.get(this.statements.columns().getFirst().member()));
        if (identity == null) {
            throw new IllegalArgumentException("The " + this.concept.name() + " has no identity.");
        }
        return identity;
    }

    private Object identityOf(final Object aggregate) {
        for (final Field field : fields(aggregate.getClass()).values()) {
            if (field.isAnnotationPresent(Identity.class)) {
                return get(aggregate, field);
            }
        }
        throw unmappable("no identity in " + aggregate.getClass().getName());
    }

    /** @return the first SQLSTATE of the exception's chain, which the gateway may wrap; empty when it has none */
    private static String sqlState(final SQLException exception) {
        for (SQLException each = exception; each != null; each = each.getNextException()) {
            if (each.getSQLState() != null) {
                return each.getSQLState();
            }
        }
        return "";
    }

    private long loadedVersion(final T aggregate) {
        return this.statements.version().isEmpty() ? 0
                : ((Number) get(aggregate, this.fields.get(this.concept.version()))).longValue();
    }

    private void setVersion(final T aggregate, final long version) {
        if (this.statements.version().isPresent()) {
            set(aggregate, this.fields.get(this.concept.version()), version);
        }
    }

    private SemanticGraphException changedByAnother(final Object identity, final long loaded) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-2", "Another instance changed the "
                + this.concept.name() + " " + identity + " since it was loaded at version " + loaded + ".",
                "Find it again, apply the change to what is stored, and save it again."));
    }

    private SemanticGraphException unmappable(final String reason) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-4", "The repository cannot map "
                + this.type.getName() + ": " + reason + ".", "Annotate one field per attribute and relationship of "
                        + "the aggregate, as the generated base classes do."));
    }

    private static Concept concept(final SemanticGraphRepositories repositories, final Class<?> type) {
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            final String name = current.getName();
            final Optional<Concept> concept = repositories.model().concepts().stream()
                    .filter(each -> name.equals(each.javaType()) && each.kind() == ConceptKind.AGGREGATE).findFirst();
            if (concept.isPresent()) {
                return concept.get();
            }
        }
        throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-4", "The repository cannot map " + type.getName()
                + ": it is no aggregate of the semantic model.", "Ask for the repository of a class annotated with "
                        + "@Aggregate, or of a subclass of one."));
    }

    /** @return the fields of the class and its superclasses by the member of the semantic model they hold */
    private static Map<String, Field> fields(final Class<?> type) {
        final Map<String, Field> fields = new HashMap<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (final Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                final String member = member(field);
                if (member != null) {
                    fields.putIfAbsent(member, field);
                }
            }
        }
        return fields;
    }

    private static String member(final Field field) {
        final String annotated;
        if (field.isAnnotationPresent(Identity.class)) {
            annotated = field.getAnnotation(Identity.class).value();
        } else if (field.isAnnotationPresent(Attribute.class)) {
            annotated = field.getAnnotation(Attribute.class).value();
        } else if (field.isAnnotationPresent(Relation.class)) {
            annotated = field.getAnnotation(Relation.class).value();
        } else if (field.isAnnotationPresent(AggregateVersion.class)) {
            annotated = "";
        } else {
            return null;
        }
        return annotated.isEmpty() ? field.getName() : annotated;
    }

    private static <C> C instance(final Class<C> type) {
        try {
            final Constructor<C> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (final ReflectiveOperationException exception) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-SPR-4", "The repository cannot map "
                    + type.getName() + ": it has no constructor without parameters.", "Give the class a constructor "
                            + "without parameters; it may be private."), exception);
        }
    }

    private static Object get(final Object target, final Field field) {
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (final IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void set(final Object target, final Field field, final Object value) {
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (final IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
