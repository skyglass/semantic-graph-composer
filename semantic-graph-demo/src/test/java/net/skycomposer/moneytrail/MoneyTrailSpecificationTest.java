package net.skycomposer.moneytrail;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.test.specification.SpecificationCheck;

/** Money Trail's scenarios cover every criterion and question of its backlog, in the words of its model. */
class MoneyTrailSpecificationTest {
    @Test
    void theScenariosAreDerivedFromTheBacklogInTheWordsOfTheModel() {
        assertThat(SpecificationCheck.of(Path.of("doc/backlog"), Path.of("doc/specification"), Path.of("doc/model.md"))
                .problems()).isEmpty();
    }
}
