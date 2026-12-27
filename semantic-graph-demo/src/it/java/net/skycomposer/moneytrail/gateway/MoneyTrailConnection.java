package net.skycomposer.moneytrail.gateway;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;

/**
 * The connection Money Trail's tests run on: through the gateway, or, when the system property
 * {@code semantic-graph.it.connection} is {@code database} (the daily build), PostgreSQL's own driver straight to the
 * database behind it (ADR-53). The example's code is the same on both; only the JDBC URL differs.
 */
public final class MoneyTrailConnection {
    /** The system property that chooses the connection. */
    public static final String PROPERTY = "semantic-graph.it.connection";

    private MoneyTrailConnection() {
    }

    /** @return whether the tests run on the database's own driver */
    public static boolean onTheDatabase() {
        return "database".equals(System.getProperty(PROPERTY));
    }

    /**
     * @param schema the test schema
     * @return the data source of the rows: {@code sgc-jdbc} through the gateway, or the database's own driver
     */
    public static DataSource rows(final TestSchema schema) {
        return onTheDatabase() ? schema.databaseDataSource() : schema.dataSource();
    }

    /**
     * @param schema the test schema
     * @return the data source of the repositories and the graph: the gateway's PostgreSQL protocol, or the database's
     *         own driver
     */
    public static DataSource repositories(final TestSchema schema) {
        return onTheDatabase() ? schema.databaseDataSource() : schema.postgresqlDataSource();
    }

    /**
     * @param schema the test schema
     * @return the JDBC URL the service is started with
     */
    public static String url(final TestSchema schema) {
        return onTheDatabase() ? schema.databaseUrl() : schema.postgresqlUrl();
    }
}
