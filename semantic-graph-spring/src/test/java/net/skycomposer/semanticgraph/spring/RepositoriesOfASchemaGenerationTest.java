package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/** Repositories record domain events only into a schema whose generation has event tables (ADR-39). */
class RepositoriesOfASchemaGenerationTest {
    private final SemanticGraphRepositories repositories = new SemanticGraphRepositories(null, SemanticModel.empty(),
            new PostgresqlDatabase(), Optional.empty());

    // [utest -> dsn~released-models-keep-their-schema-generation~1]
    @Test
    void recordsEventsIntoASchemaOfTheCurrentGenerationAndNotIntoOneOfTheFirst() {
        assertThat(this.repositories.recordsEvents()).isTrue();
        assertThat(this.repositories.schemaGeneration(1).recordsEvents()).isFalse();
        assertThat(this.repositories.schemaGeneration(2).recordsEvents()).isTrue();
    }

    @Test
    @SuppressWarnings("removal")
    void keepsTheSchemaGenerationThroughTheDeprecatedDeadLetters() {
        assertThat(this.repositories.schemaGeneration(1).deadLetters("sgc_apply.dead_letter").recordsEvents())
                .isFalse();
    }
}
