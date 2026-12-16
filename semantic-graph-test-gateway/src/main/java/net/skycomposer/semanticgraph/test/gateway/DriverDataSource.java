package net.skycomposer.semanticgraph.test.gateway;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;

import javax.sql.DataSource;

/** A data source that opens a new connection of one driver, URL, and login on every call, for tests. */
final class DriverDataSource implements DataSource {
    private final Driver driver;
    private final String url;
    private final String user;
    private final String password;
    private int loginTimeout;
    private PrintWriter logWriter;

    DriverDataSource(final Driver driver, final String url, final String user, final String password) {
        this.driver = driver;
        this.url = url;
        this.user = user;
        this.password = password;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return getConnection(this.user, this.password);
    }

    @Override
    public Connection getConnection(final String username, final String secret) throws SQLException {
        final Properties properties = new Properties();
        properties.setProperty("user", username);
        properties.setProperty("password", secret);
        final Connection connection = this.driver.connect(this.url, properties);
        if (connection == null) {
            throw new SQLException("The driver " + this.driver.getClass().getName() + " does not accept " + this.url);
        }
        return connection;
    }

    @Override
    public PrintWriter getLogWriter() {
        return this.logWriter;
    }

    @Override
    public void setLogWriter(final PrintWriter writer) {
        this.logWriter = writer;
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
        throw new SQLFeatureNotSupportedException("No parent logger");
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
