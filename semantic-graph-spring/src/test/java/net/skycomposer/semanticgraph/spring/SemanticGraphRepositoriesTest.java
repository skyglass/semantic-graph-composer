package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

class SemanticGraphRepositoriesTest {
    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void answersADeadLetterOfTheVersionGuardAsAConflictAndAnyOtherAsARefusal() {
        final SemanticGraphException conflict = SemanticGraphRepositories.refusal("Payment:p-2:1", "P0001",
                "ERROR: E-SGR-SQL-6: Another save changed the wallet w-1 first: it is at version 2, and this save "
                        + "writes version 2.");
        final SemanticGraphException other = SemanticGraphRepositories.refusal("Payment:p-9:1", "23505",
                "ERROR: duplicate key value violates unique constraint \"payment_pkey\"");

        assertThat(conflict.code()).isEqualTo("E-SGR-SPR-7");
        assertThat(conflict.getMessage()).contains("Payment:p-2:1", "applied none of its writes",
                "E-SGR-SQL-6: Another save changed the wallet w-1 first", "never send the refused transaction again")
                .doesNotContain("ERROR:");
        assertThat(other.code()).isEqualTo("E-SGR-SPR-8");
        assertThat(other.getMessage()).contains("Payment:p-9:1", "SQLSTATE 23505", "duplicate key");
    }

    @Test
    void keepsAPendingAndAnAppliedOutcomeWithoutARefusal() {
        assertThat(SaveOutcome.PENDING.refusal()).isEmpty();
        assertThat(SaveOutcome.APPLIED.state()).isEqualTo(SaveOutcome.State.APPLIED);
        assertThat(SaveOutcome.refused(SemanticGraphRepositories.refusal("k:1:1", "P0001", "E-SGR-SQL-6: x"))
                .state()).isEqualTo(SaveOutcome.State.REFUSED);
    }
}
