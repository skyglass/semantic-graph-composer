package net.skycomposer.semanticgraph.hibernate.bdd;

import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import javax.sql.DataSource;

/**
 * A data source that stands in for SQL Gateway Composer in the scenarios: it records every statement Hibernate sends,
 * and answers a write with one row, or, as the gateway answers an asynchronous write, without a row count.
 */
public final class RecordingGateway implements DataSource {
    private final List<String> statements = new CopyOnWriteArrayList<>();
    private volatile int rows = 1;

    /** Answers every write from now on as the gateway answers an asynchronous write: 0 rows. */
    public void answerWithoutRowCount() {
        this.rows = 0;
    }

    /** @return the statements sent, in order */
    public List<String> statements() {
        return List.copyOf(this.statements);
    }

    @Override
    public Connection getConnection() {
        return proxy(Connection.class, (proxy, method, arguments) -> switch (method.getName()) {
        case "prepareStatement" -> {
            this.statements.add((String) arguments[0]);
            yield statement(PreparedStatement.class);
        }
        case "createStatement" -> statement(Statement.class);
        case "isValid" -> true;
        case "getTransactionIsolation" -> Connection.TRANSACTION_READ_COMMITTED;
        default -> defaultValue(method);
        });
    }

    @Override
    public Connection getConnection(final String username, final String password) {
        return getConnection();
    }

    private <T> T statement(final Class<T> type) {
        return proxy(type, (proxy, method, arguments) -> switch (method.getName()) {
        case "executeUpdate" -> {
            if (arguments != null && arguments.length > 0 && arguments[0] instanceof final String sql) {
                this.statements.add(sql);
            }
            yield this.rows;
        }
        case "getUpdateCount" -> this.rows;
        case "executeBatch" -> new int[0];
        default -> defaultValue(method);
        });
    }

    private static Object defaultValue(final Method method) {
        final Class<?> type = method.getReturnType();
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class || type == long.class || type == short.class) {
            return type == long.class ? 0L : type == short.class ? (short) 0 : 0;
        }
        return null;
    }

    private static <T> T proxy(final Class<T> type, final InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(RecordingGateway.class.getClassLoader(), new Class<?>[] { type },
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
        throw new SQLFeatureNotSupportedException();
    }

    @Override
    public <T> T unwrap(final Class<T> iface) {
        return null;
    }

    @Override
    public boolean isWrapperFor(final Class<?> iface) {
        return false;
    }
}
