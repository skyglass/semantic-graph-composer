package net.skycomposer.semanticgraph.test;

import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import javax.sql.DataSource;

/**
 * A data source that stands in for SQL Gateway Composer's PostgreSQL protocol in tests (ADR-32). It records every
 * statement the application sends, with the markers it carries, and either answers as the gateway does or forwards
 * everything to a real gateway:
 * <ul>
 * <li>{@link #answering()} answers by the rules of {@link GatewayContract}: an asynchronous write without a row count and
 * with the warning {@code W-SGC-96}; a synchronous write after an asynchronous one in the same transaction refused with
 * {@code E-SGC-94}; an asynchronous statement that is no plain write (an {@code INSERT ... SELECT}, a {@code RETURNING},
 * a graph write through {@code cypher(...)}) refused with {@code E-SGC-93}; a synchronous write with one row. It holds
 * no data, so it refuses queries.</li>
 * <li>{@link #forwardingTo(DataSource)} sends every statement to the real gateway and passes on its answers.</li>
 * </ul>
 * The same contract runs against both, so the answering stand-in cannot drift from the gateway.
 */
public final class GatewayStandIn implements DataSource {
    /** The gateway's leading marker of an asynchronous write. */
    public static final String ASYNCHRONOUS = "/* sgc: async */";
    /** The gateway's leading marker of a synchronous statement. */
    public static final String SYNCHRONOUS = "/* sgc: sync */";

    private static final Set<String> WRITES = Set.of("INSERT", "UPDATE", "DELETE", "MERGE");
    private static final String FEATURE_NOT_SUPPORTED = "0A000";
    private static final String INVALID_TRANSACTION_STATE = "25000";

    private final Optional<DataSource> gateway;
    private final List<String> statements = new CopyOnWriteArrayList<>();
    private volatile boolean withoutRowCount;

    private GatewayStandIn(final Optional<DataSource> gateway) {
        this.gateway = gateway;
    }

    /** @return a stand-in that answers as the gateway does, without a gateway */
    public static GatewayStandIn answering() {
        return new GatewayStandIn(Optional.empty());
    }

    /**
     * @param gateway the data source of a real gateway
     * @return a stand-in that sends every statement to the gateway and records it
     */
    public static GatewayStandIn forwardingTo(final DataSource gateway) {
        return new GatewayStandIn(Optional.of(gateway));
    }

    /** @return whether a real gateway answers */
    public boolean forwards() {
        return this.gateway.isPresent();
    }

    /**
     * Answers every write from now on without a row count, also a synchronous one, which the gateway never does: a fault
     * that shows how the application treats a lost row count.
     *
     * @throws IllegalStateException when a real gateway answers
     */
    public void answerEveryWriteWithoutRowCount() {
        if (forwards()) {
            throw new IllegalStateException("A real gateway answers through this stand-in; only an answering stand-in "
                    + "can answer a write without a row count.");
        }
        this.withoutRowCount = true;
    }

    /** @return the statements sent, in order, with their markers */
    public List<String> statements() {
        return List.copyOf(this.statements);
    }

    @Override
    public Connection getConnection() throws SQLException {
        if (this.gateway.isPresent()) {
            return forwarding(Connection.class, this.gateway.get().getConnection());
        }
        return new AnsweringConnection().proxy();
    }

    @Override
    public Connection getConnection(final String username, final String password) throws SQLException {
        if (this.gateway.isPresent()) {
            return forwarding(Connection.class, this.gateway.get().getConnection(username, password));
        }
        return getConnection();
    }

    /** Records each statement text a forwarded call carries, and wraps the statements it creates. */
    private <T> T forwarding(final Class<T> type, final Object target) {
        return proxy(type, (proxy, method, arguments) -> {
            if (arguments != null && arguments.length > 0 && arguments[0] instanceof final String sql
                    && carriesStatement(method.getName())) {
                this.statements.add(sql);
            }
            final Object result;
            try {
                result = method.invoke(target, arguments);
            } catch (final InvocationTargetException exception) {
                throw exception.getCause();
            }
            if (result instanceof final PreparedStatement statement) {
                return forwarding(PreparedStatement.class, statement);
            }
            if (result instanceof final Statement statement && !(result instanceof PreparedStatement)) {
                return forwarding(Statement.class, statement);
            }
            return result;
        });
    }

    private static boolean carriesStatement(final String method) {
        return method.startsWith("prepare") || method.startsWith("execute") || "addBatch".equals(method);
    }

    /**
     * The kind of a statement as the gateway reads it: its leading marker, whether it writes, and whether it is a plain
     * write: one {@code INSERT} of a {@code VALUES} list, {@code UPDATE}, {@code DELETE}, or {@code MERGE}, without
     * {@code RETURNING}. A graph statement ({@code cypher(...)}) counts as a write that is not plain.
     */
    record Kind(boolean asynchronous, boolean write, boolean plain) {
        static Kind of(final String sql) {
            String text = sql.strip();
            final boolean asynchronous = text.startsWith(ASYNCHRONOUS);
            if (asynchronous) {
                text = text.substring(ASYNCHRONOUS.length()).strip();
            } else if (text.startsWith(SYNCHRONOUS)) {
                text = text.substring(SYNCHRONOUS.length()).strip();
            }
            final int end = text.indexOf(' ');
            final String verb = (end < 0 ? text : text.substring(0, end)).toUpperCase(Locale.ROOT);
            final String upper = text.toUpperCase(Locale.ROOT);
            final boolean graph = upper.contains("CYPHER(");
            final boolean write = WRITES.contains(verb) || graph;
            final boolean plain = WRITES.contains(verb) && !upper.contains(" RETURNING ")
                    && !(verb.equals("INSERT") && !upper.contains(" VALUES"));
            return new Kind(asynchronous, write, plain);
        }
    }

    /** A connection that answers as the gateway does, one transaction at a time. */
    private final class AnsweringConnection {
        private boolean autoCommit = true;
        private boolean asynchronousTransaction;
        private boolean closed;

        Connection proxy() {
            return GatewayStandIn.proxy(Connection.class, this::invoke);
        }

        private Object invoke(final Object proxy, final Method method, final Object[] arguments) throws SQLException {
            return switch (method.getName()) {
            case "prepareStatement" -> {
                final String sql = (String) arguments[0];
                GatewayStandIn.this.statements.add(sql);
                yield new AnsweringStatement(this, (Connection) proxy, Optional.of(sql)).proxy(PreparedStatement.class);
            }
            case "createStatement" -> new AnsweringStatement(this, (Connection) proxy, Optional.empty())
                    .proxy(Statement.class);
            case "setAutoCommit" -> {
                this.autoCommit = (Boolean) arguments[0];
                this.asynchronousTransaction = false;
                yield null;
            }
            case "getAutoCommit" -> this.autoCommit;
            case "commit", "rollback" -> {
                this.asynchronousTransaction = false;
                yield null;
            }
            case "close" -> {
                this.closed = true;
                yield null;
            }
            case "isClosed" -> this.closed;
            case "isValid" -> !this.closed;
            case "getTransactionIsolation" -> Connection.TRANSACTION_READ_COMMITTED;
            case "unwrap" -> throw new SQLFeatureNotSupportedException("The stand-in of the gateway wraps nothing.");
            default -> defaultValue(method);
            };
        }

        /** @return the row count of the answer, as the gateway answers the statement */
        int answer(final String sql, final List<SQLWarning> warnings) throws SQLException {
            final Kind kind = Kind.of(sql);
            if (kind.asynchronous() && kind.write()) {
                if (!kind.plain()) {
                        throw new SQLException("E-SGC-93: The statement cannot be taken asynchronously: only one INSERT of "
                            + "a VALUES list, UPDATE, DELETE, or MERGE without RETURNING can. Send it synchronously.",
                            FEATURE_NOT_SUPPORTED);
                }
                if (!this.autoCommit) {
                    this.asynchronousTransaction = true;
                }
                warnings.add(new SQLWarning("W-SGC-96: The asynchronous write is accepted into the write log and "
                        + "applied later; it reports no row count."));
                return 0;
            }
            if (kind.write() && this.asynchronousTransaction) {
                throw new SQLException("E-SGC-94: A transaction with an asynchronous write cannot also write "
                        + "synchronously; write the two in transactions of their own.", INVALID_TRANSACTION_STATE);
            }
            return kind.write() && !GatewayStandIn.this.withoutRowCount ? 1 : 0;
        }
    }

    /** A statement of an answering connection. */
    private final class AnsweringStatement {
        private final AnsweringConnection connection;
        private final Connection owner;
        private final Optional<String> prepared;
        private final List<String> batch = new ArrayList<>();
        private final List<SQLWarning> warnings = new ArrayList<>();
        private int updateCount = -1;

        AnsweringStatement(final AnsweringConnection connection, final Connection owner, final Optional<String> prepared) {
            this.connection = connection;
            this.owner = owner;
            this.prepared = prepared;
        }

        <T> T proxy(final Class<T> type) {
            return GatewayStandIn.proxy(type, this::invoke);
        }

        private Object invoke(final Object proxy, final Method method, final Object[] arguments) throws SQLException {
            final Optional<String> given = arguments != null && arguments.length > 0
                    && arguments[0] instanceof final String sql ? Optional.of(sql) : Optional.empty();
            return switch (method.getName()) {
            case "executeUpdate", "executeLargeUpdate" -> {
                final int rows = execute(sql(given));
                yield method.getReturnType() == long.class ? (Object) (long) rows : (Object) rows;
            }
            case "execute" -> {
                execute(sql(given));
                yield false;
            }
            case "addBatch" -> {
                this.batch.add(sql(given));
                yield null;
            }
            case "executeBatch", "executeLargeBatch" -> executeBatch(method.getReturnType() == long[].class);
            case "clearBatch" -> {
                this.batch.clear();
                yield null;
            }
            case "executeQuery" -> throw new SQLFeatureNotSupportedException("The answering stand-in of the gateway "
                    + "holds no rows; read through a real gateway with GatewayStandIn.forwardingTo.");
            case "getUpdateCount" -> this.updateCount;
            case "getLargeUpdateCount" -> (long) this.updateCount;
            case "getWarnings" -> warnings();
            case "clearWarnings" -> {
                this.warnings.clear();
                yield null;
            }
            case "getConnection" -> this.owner;
            default -> defaultValue(method);
            };
        }

        private String sql(final Optional<String> given) {
            if (given.isPresent()) {
                GatewayStandIn.this.statements.add(given.get());
                return given.get();
            }
            return this.prepared.orElseThrow(() -> new IllegalStateException("A statement without SQL was executed."));
        }

        private int execute(final String sql) throws SQLException {
            this.updateCount = this.connection.answer(sql, this.warnings);
            return this.updateCount;
        }

        private Object executeBatch(final boolean large) throws SQLException {
            final int[] counts = new int[this.batch.size()];
            for (int index = 0; index < counts.length; index++) {
                counts[index] = this.connection.answer(this.batch.get(index), this.warnings);
            }
            this.batch.clear();
            return large ? java.util.Arrays.stream(counts).asLongStream().toArray() : counts;
        }

        private SQLWarning warnings() {
            if (this.warnings.isEmpty()) {
                return null;
            }
            final SQLWarning first = this.warnings.get(0);
            for (int index = 1; index < this.warnings.size(); index++) {
                this.warnings.get(index - 1).setNextWarning(this.warnings.get(index));
            }
            return first;
        }
    }

    private static Object defaultValue(final Method method) {
        final Class<?> type = method.getReturnType();
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == short.class) {
            return (short) 0;
        }
        return null;
    }

    private static <T> T proxy(final Class<T> type, final InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(GatewayStandIn.class.getClassLoader(), new Class<?>[] { type },
                handler));
    }

    @Override
    public PrintWriter getLogWriter() {
        return null;
    }

    @Override
    public void setLogWriter(final PrintWriter out) {
        // nothing to log
    }

    @Override
    public void setLoginTimeout(final int seconds) {
        // no login
    }

    @Override
    public int getLoginTimeout() {
        return 0;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException("The stand-in of the gateway logs nothing.");
    }

    @Override
    public <T> T unwrap(final Class<T> iface) throws SQLException {
        throw new SQLFeatureNotSupportedException("The stand-in of the gateway wraps nothing.");
    }

    @Override
    public boolean isWrapperFor(final Class<?> iface) {
        return false;
    }
}
