package net.skycomposer.moneytrail.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.MigrationHistory;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/** Money Trail's schema through a real gateway, with the library's test kit as any client application uses it. */
@SemanticGraphTest(schema = "money_trail")
class MoneyTrailSchemaIT {
    @Test
    void appliesTheReleasedMigrationsOnceThroughTheGateway(final TestSchema schema) {
        final MoneyTrailBank bank = new MoneyTrailBank(schema);
        assertThat(bank.open()).as("migrations of releases 1 to 3 applied on an empty schema").isEqualTo(3);
        assertThat(bank.open()).as("migrations applied on a schema that has them").isZero();
        assertThat(bank.tables()).contains("customer", "account", "transfer", "customer_owns", "account_paid_to",
                "customer_co_owner_of", "semantic_graph_schema_history");
    }

    @Test
    void keepsTheOwnerNameOfReleaseOneWhileReleaseTwoAddsTheBeneficialOwner(final TestSchema schema) {
        final JdbcTemplate rows = new JdbcTemplate(schema.dataSource());
        SemanticGraphMigrations.apply(schema.dataSource(), Optional.of(schema.schema()),
                MoneyTrailSchemaIT.class.getClassLoader(), Optional.of("1"));
        rows.update("INSERT INTO account (account_number, kind, owner_name) VALUES (?, ?, ?)", "A-9", "personal",
                "Anna Svensson");

        new MoneyTrailBank(schema).open();
        rows.update("INSERT INTO customer (customer_id, full_name) VALUES (?, ?)", "anna", "Anna Svensson");
        rows.update("UPDATE account SET beneficial_owner_id = ? WHERE account_number = ?", "anna", "A-9");

        assertThat(rows.queryForMap("SELECT owner_name, beneficial_owner_id FROM account WHERE account_number = ?",
                "A-9")).isEqualTo(Map.of("owner_name", "Anna Svensson", "beneficial_owner_id", "anna"));
    }

    @Test
    void replaysEveryReleasedMigrationToTheNewestModel(final TestSchema schema) {
        assertThat(MigrationHistory.of(MoneyTrailBank.MODEL, MoneyTrailSchemaIT.class.getClassLoader())
                .assertReplays(schema.environment())).containsExactly("0", "1", "2");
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
