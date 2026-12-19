package net.skycomposer.semanticgraph.sql.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

class NativeQueryCheckTest {
    /** A bank: a customer owns many accounts, an account pays many accounts and has one branch address. */
    private static final SemanticModel BANK = new SemanticModel("urn:bank#", "bank", List.of(
            aggregate("Customer", "customerId", List.of(new Attribute("fullName", Datatype.TEXT, true)),
                    List.of(new Relationship("owns", "Account", Cardinality.MANY, "", false, false))),
            aggregate("Account", "accountNumber", List.of(new Attribute("balance", Datatype.DECIMAL, false)),
                    List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", false, false),
                            new Relationship("branch", "Address", Cardinality.OPTIONAL, "", false, false),
                            new Relationship("manager", "Customer", Cardinality.OPTIONAL, "", false, false))),
            new Concept("Address", "com.example.Address", ConceptKind.VALUE_OBJECT, "", "", List.of(), null,
                    List.of(new Attribute("city", Datatype.TEXT, false)), List.of(), List.of(), false)),
            List.of());

    private static Concept aggregate(final String name, final String identity, final List<Attribute> attributes,
            final List<Relationship> relations) {
        return new Concept(name, "com.example." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), new ArrayList<>(attributes), new ArrayList<>(relations),
                List.of(), false);
    }

    private static List<String> check(final String sql) {
        return new PostgresqlDatabase().checkNativeQuery(BANK, "money-received", sql);
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void reportsAQueryOfATableWithTombstonesThatDoesNotLeaveThemOut() {
        final SemanticModel wallets = new SemanticModel("urn:bank#", "bank", List.of(new Concept("Wallet",
                "com.example.Wallet", ConceptKind.AGGREGATE, "", "", List.of(), new Attribute("walletId", Datatype.TEXT,
                        true), List.of(new Attribute("version", Datatype.BIGINT, true)), List.of(), List.of(), true,
                "version"), aggregate("Payment", "paymentId", List.of(), List.of(new Relationship("wallet", "Wallet",
                        Cardinality.ONE, "", false, false)))), List.of());

        assertThat(new PostgresqlDatabase().checkNativeQuery(wallets, "wallets", "SELECT w.wallet_id FROM wallet w"))
                .singleElement().asString().startsWith("E-SGR-SQL-8").contains("table wallet",
                        "deleted_at IS NULL");
        assertThat(new PostgresqlDatabase().checkNativeQuery(wallets, "wallets",
                "SELECT w.wallet_id FROM wallet w WHERE w.deleted_at IS NULL")).isEmpty();
        assertThat(new PostgresqlDatabase().checkNativeQuery(wallets, "deleted",
                "SELECT wallet_id FROM wallet WHERE deleted_at IS NOT NULL")).as("a query of deleted aggregates")
                .isEmpty();
        assertThat(new PostgresqlDatabase().checkNativeQuery(wallets, "history",
                "SELECT p.payment_id, w.wallet_id FROM payment p JOIN wallet w ON w.wallet_id = p.wallet_id"))
                .as("a reference followed into a deleted wallet keeps the history whole").isEmpty();
        assertThat(new PostgresqlDatabase().checkNativeQuery(wallets, "joined on more", "SELECT p.payment_id FROM "
                + "payment p JOIN wallet w ON w.wallet_id = p.wallet_id AND w.version > 1"))
                .as("a join on more than the identity reads the table itself").singleElement().asString()
                .startsWith("E-SGR-SQL-8");
    }

    // [utest -> dsn~sql-generated-by-a-module-per-database~1]
    @Test
    void acceptsAQueryInTheWordsOfTheModelWithBoundParameters() {
        assertThat(check("""
                WITH received AS (SELECT p.target_id AS account FROM account_paid_to p WHERE p.source_id = :account)
                SELECT c.full_name, a.balance, a.branch, a.manager_id, count(*) AS payments
                FROM customer c JOIN customer_owns o ON o.source_id = c.customer_id
                JOIN account a ON a.account_number = o.target_id
                WHERE a.account_number IN (SELECT account FROM received) AND a.balance > 100
                GROUP BY c.full_name, a.balance, a.branch, a.manager_id ORDER BY payments DESC LIMIT 10""")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "SELEC full_name FROM customer|E-SGR-SQL-1|cannot be read as SQL",
        "DELETE FROM customer WHERE customer_id = :customer|E-SGR-SQL-2|is not a SELECT",
        "SELECT full_name FROM client|E-SGR-SQL-3|(line 1) names the table client",
        "SELECT nickname FROM customer|E-SGR-SQL-4|(line 1) names the column nickname, which no table of the query has",
        "SELECT c.balance FROM customer c|E-SGR-SQL-4|names the column balance, which the table customer does not have",
        "SELECT full_name FROM customer WHERE customer_id = 'anna'|E-SGR-SQL-5|has the value 'anna' written"})
    void refusesWhatTheModelDoesNotHave(final String sql, final String code, final String named) {
        assertThat(check(sql)).singleElement().asString().startsWith(code + ":")
                .contains("money-received", named);
    }

    @Test
    void reportsEveryProblemOfAQueryOnce() {
        assertThat(check("SELECT nickname, nickname FROM customer WHERE full_name = 'x' OR full_name = 'x'"))
                .hasSize(2);
    }

    @Test
    void namesTheLineOfTheProblem() {
        assertThat(check("""
                SELECT full_name,
                       nickname
                FROM customer""")).singleElement().asString().contains("(line 2) names the column nickname");
    }

    @Test
    void readsQuotedAndSchemaQualifiedNames() {
        assertThat(check("SELECT \"full_name\" FROM money_trail.\"customer\" WHERE customer_id = :customer"))
                .isEmpty();
    }
}
