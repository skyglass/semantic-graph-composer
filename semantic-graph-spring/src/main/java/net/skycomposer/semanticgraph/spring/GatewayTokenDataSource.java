package net.skycomposer.semanticgraph.spring;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLInvalidAuthorizationSpecException;
import java.sql.SQLTransientConnectionException;
import java.util.Properties;
import java.util.logging.Logger;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * The connections of a workspace's application: each logs in to the gateway through {@code sgc-jdbc} as the
 * workspace's role, with the token supplier as its connection property {@code sgc.tokenSupplier}, so the driver logs in
 * again with a fresh token when the gateway ended a session at its token's expiry (GH-81, K1). The pool in front of it
 * retires a connection before its token expires.
 */
public final class GatewayTokenDataSource implements DataSource {
    /** The connection property of {@code sgc-jdbc} that takes a token supplier. */
    static final String TOKEN_SUPPLIER = "sgc.tokenSupplier";
    private final String url;
    private final String user;
    private final WorkspaceTokenSupplier tokens;
    private int loginTimeout;

    /**
     * @param url    the gateway's JDBC URL
     * @param user   the workspace's role
     * @param tokens the client's tokens
     */
    public GatewayTokenDataSource(final String url, final String user, final WorkspaceTokenSupplier tokens) {
        this.url = url;
        this.user = user;
        this.tokens = tokens;
    }

    /**
     * @return a new connection, logged in with a token of the client
     * @throws SQLException {@code 08001} when the token endpoint does not answer, {@code 28000} when it refuses the
     *                      client, each with the library's code as its cause
     */
    @Override
    public Connection getConnection() throws SQLException {
        try {
            this.tokens.get();
        } catch (final SemanticGraphException refused) {
            throw sqlException(refused);
        }
        final Properties properties = new Properties();
        properties.setProperty("user", this.user);
        properties.put(TOKEN_SUPPLIER, this.tokens);
        final Driver driver = DriverManager.getDriver(this.url);
        return driver.connect(this.url, properties);
    }

    /**
     * @param refused a refusal of the token endpoint
     * @return its SQL form: {@code 28000} for a refused client, {@code 08001} for an endpoint that does not answer
     */
    static SQLException sqlException(final SemanticGraphException refused) {
        return "E-SGR-SPR-27".equals(refused.code())
                ? new SQLInvalidAuthorizationSpecException(refused.getMessage(), "28000", refused)
                : new SQLTransientConnectionException(refused.getMessage(), "08001", refused);
    }

    @Override
    public Connection getConnection(final String username, final String password) throws SQLException {
        throw new SQLFeatureNotSupportedException("A workspace's application logs in only with its client's token.");
    }

    @Override
    public PrintWriter getLogWriter() {
        return null;
    }

    @Override
    public void setLogWriter(final PrintWriter out) {
        // no log writer: the driver logs through its own logger
    }

    @Override
    public void setLoginTimeout(final int seconds) {
        this.loginTimeout = seconds;
    }

    @Override
    public int getLoginTimeout() {
        return this.loginTimeout;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException("no parent logger");
    }

    @Override
    public <T> T unwrap(final Class<T> type) throws SQLException {
        if (type.isInstance(this)) {
            return type.cast(this);
        }
        throw new SQLException("Not a wrapper of " + type.getName());
    }

    @Override
    public boolean isWrapperFor(final Class<?> type) {
        return type.isInstance(this);
    }
}
