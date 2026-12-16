package net.skycomposer.semanticgraph.gateway;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;

import net.skycomposer.semanticgraph.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.GatewayContract;

/**
 * The gateway contract against the real gateway's PostgreSQL protocol (ADR-32): the same rules the answering stand-in
 * passes on every build, so the stand-in cannot drift from the gateway.
 */
// [itest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
// [itest -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
@ExtendWith(GatewayEnvironment.Extension.class)
class RealGatewayContractIT extends GatewayContract {
    private static TestSchema contract;

    @BeforeAll
    static void createTheTable() throws SQLException {
        contract = GatewayEnvironment.shared().isolated("contract");
        try (Connection connection = contract.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + contract.schema() + ".contract (id text PRIMARY KEY, label text)");
        }
    }

    @Override
    protected DataSource gateway() {
        return contract.postgresqlDataSource();
    }

    @Override
    protected String table() {
        return contract.schema() + ".contract";
    }
}
