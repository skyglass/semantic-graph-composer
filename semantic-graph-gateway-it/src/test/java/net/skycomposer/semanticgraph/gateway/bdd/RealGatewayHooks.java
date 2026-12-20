package net.skycomposer.semanticgraph.gateway.bdd;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import org.hibernate.cfg.AvailableSettings;

import io.cucumber.java.AfterAll;
import io.cucumber.java.Scenario;
import io.cucumber.java.After;
import io.cucumber.java.BeforeAll;
import net.skycomposer.semanticgraph.hibernate.bdd.GatewayLevel;
import net.skycomposer.semanticgraph.test.GatewayStandIn;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;

/** Puts the scenarios on the real gateway: a schema of their own with the scenarios' tables, through its PostgreSQL protocol. */
public class RealGatewayHooks {
    @BeforeAll
    public static void atTheRealGateway() throws SQLException {
        final TestSchema persistence = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR))).isolated("persistence");
        try (Connection connection = persistence.postgresqlDataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + persistence.schema() + ".shipment (shipmentId text PRIMARY KEY, "
                    + "destination text)");
            statement.execute("CREATE TABLE " + persistence.schema() + ".customer (customerId text PRIMARY KEY, "
                    + "fullName text)");
        }
        GatewayLevel.atTheRealGateway(() -> GatewayStandIn.forwardingTo(persistence.postgresqlDataSource()),
                // W-SGC-96 answers every asynchronous write; RealGatewayContractIT asserts it instead of printing it.
                Map.of(AvailableSettings.DEFAULT_SCHEMA, persistence.schema(), AvailableSettings.LOG_JDBC_WARNINGS,
                        false));
    }

    /** Names the log of the gateway a failed scenario used, so its cause is one file away. */
    @After(order = Integer.MAX_VALUE)
    public void nameTheGatewayLog(final Scenario scenario) {
        if (scenario.isFailed()) {
            scenario.log("The log of the gateway this scenario used: " + GatewayEnvironment.gatewayLog());
        }
    }

    @AfterAll
    public static void closeTheGateway() {
        GatewayEnvironment.release();
    }
}
