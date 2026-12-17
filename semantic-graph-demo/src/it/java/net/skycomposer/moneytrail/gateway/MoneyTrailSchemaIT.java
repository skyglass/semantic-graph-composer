package net.skycomposer.moneytrail.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/** Money Trail's schema through a real gateway, with the library's test kit as any client application uses it. */
@SemanticGraphTest(schema = "money_trail")
class MoneyTrailSchemaIT {
    @Test
    void appliesTheGeneratedMigrationOnceThroughTheGateway(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        assertThat(bank.open()).as("migrations applied on an empty schema").isEqualTo(1);
        assertThat(bank.open()).as("migrations applied on a schema that has them").isZero();
        assertThat(bank.tables()).contains("customer", "account", "transfer", "customer_owns", "account_paid_to",
                "customer_co_owner_of", "semantic_graph_schema_history");
    }

    @Test
    void answersTheNativeQueryThroughTheGateway(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        bank.open();
        bank.owns("Anna", "A-1");
        bank.paid("A-1", "B-2");
        bank.paid("A-1", "C-3");
        assertThat(bank.paidByNatively("Anna")).containsExactly("B-2", "C-3");
    }
}
