package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

class SemanticGraphTransactionManagerTest {
    private static final String REFUSAL = "ERROR: E-SGC-131: The idempotency key 'Payment:p-1:1' of the schema "
            + "'payments' belongs to another transaction: a resend must repeat the same statements, values, search "
            + "path, and role.";

    private final SemanticGraphTransactionManager manager = new SemanticGraphTransactionManager(
            new SimpleDriverDataSource());

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void answersACommitRefusedForAUsedKeyWithTheLibrarysError() {
        final RuntimeException answered = this.manager.translateException("JDBC commit", new SQLException(REFUSAL,
                "22023"));

        assertThat(answered).isInstanceOfSatisfying(SemanticGraphException.class, refusal -> {
            assertThat(refusal.code()).isEqualTo("E-SGR-SPR-12");
            assertThat(refusal.getMessage()).contains("applied none of it", "'Payment:p-1:1'",
                    "Find the aggregates again", "never resend the refused transaction").doesNotContain("ERROR:");
        });
    }

    @Test
    void answersEveryOtherFailureAsSpringDoes() {
        assertThat(this.manager.translateException("JDBC commit", new SQLException("connection lost", "08006")))
                .isInstanceOf(DataAccessException.class);
        assertThat(this.manager.translateException("JDBC commit", new SQLException("invalid value", "22023")))
                .as("the SQLSTATE alone is no refusal of a used key").isInstanceOf(DataAccessException.class);
    }

    @Test
    void findsTheRefusalAmongChainedExceptions() {
        final SQLException batch = new SQLException("batch failed", "XX000");
        batch.setNextException(new SQLException(REFUSAL, "22023"));

        assertThat(SemanticGraphRepositories.differentTransactionUnderAUsedKey(batch)).hasValueSatisfying(
                refusal -> assertThat(refusal.code()).isEqualTo("E-SGR-SPR-12"));
    }
}
