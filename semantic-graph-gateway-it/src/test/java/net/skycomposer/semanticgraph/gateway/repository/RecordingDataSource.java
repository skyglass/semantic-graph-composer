package net.skycomposer.semanticgraph.gateway.repository;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * One session of the gateway's PostgreSQL protocol that records each statement the repository prepares and the
 * gateway's warnings to it and to their commit.
 */
final class RecordingDataSource {
    private final SingleConnectionDataSource session;
    private final List<String> statements = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final DataSource recording;

    RecordingDataSource(final DataSource postgresql) throws SQLException {
        this.session = new SingleConnectionDataSource(postgresql.getConnection(), true);
        this.recording = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> {
                    if ("equals".equals(method.getName())) {
                        return proxy == arguments[0];
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    final Object result = invoke(this.session, method, arguments);
                    return result instanceof final Connection connection ? recorded(connection) : result;
                });
    }

    DataSource dataSource() {
        return this.recording;
    }

    /** Forgets what was recorded. */
    void clear() {
        this.statements.clear();
        this.warnings.clear();
    }

    List<String> statements() {
        return List.copyOf(this.statements);
    }

    List<String> warnings() {
        return List.copyOf(this.warnings);
    }

    void close() {
        this.session.destroy();
    }

    private Connection recorded(final Connection connection) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[] { Connection.class },
                (proxy, method, arguments) -> {
                    final Object result = invoke(connection, method, arguments);
                    if ("commit".equals(method.getName())) {
                        // The gateway answers an asynchronous transaction at its commit, with W-SGC-96.
                        for (SQLWarning warning = connection.getWarnings(); warning != null;
                                warning = warning.getNextWarning()) {
                            this.warnings.add(warning.getMessage());
                        }
                        connection.clearWarnings();
                    }
                    if (result instanceof final PreparedStatement statement && "prepareStatement".equals(
                            method.getName())) {
                        this.statements.add((String) arguments[0]);
                        return recorded(statement);
                    }
                    return result;
                });
    }

    private PreparedStatement recorded(final PreparedStatement statement) {
        return (PreparedStatement) Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
                new Class<?>[] { PreparedStatement.class }, (proxy, method, arguments) -> {
                    final Object result = invoke(statement, method, arguments);
                    if ("executeUpdate".equals(method.getName())) {
                        for (SQLWarning warning = statement.getWarnings(); warning != null;
                                warning = warning.getNextWarning()) {
                            this.warnings.add(warning.getMessage());
                        }
                    }
                    return result;
                });
    }

    private static Object invoke(final Object target, final java.lang.reflect.Method method, final Object[] arguments)
            throws Throwable {
        try {
            return method.invoke(target, arguments);
        } catch (final InvocationTargetException exception) {
            throw exception.getCause();
        }
    }
}
