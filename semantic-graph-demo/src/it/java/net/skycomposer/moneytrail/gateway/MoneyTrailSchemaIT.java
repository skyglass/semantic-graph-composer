package net.skycomposer.moneytrail.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/** Money Trail's schema through a real gateway, with the library's test kit as any client application uses it. */
@SemanticGraphTest(schema = "money_trail")
class MoneyTrailSchemaIT {
    @Test
    void opensTheBankTwiceThroughTheGateway(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        bank.open();
        bank.open();
        assertThat(bank.tables()).contains("customer", "account", "transfer", "customer_owns", "account_paid_to",
                "customer_co_owner_of");
    }
}
