package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.test.RandomModels;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/**
 * Fifty random semantic models through the real gateway (ADR-32): the relational schema and the property graph of each
 * apply twice, the second time without effect. The thousand-model properties without a database run on every build
 * ({@code GeneratedStatementsPropertyTest}).
 */
@SemanticGraphTest(schema = "random")
class RandomSchemasThroughTheGatewayIT {
    private static final int MODELS = 50;

    // [itest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Test
    void everyGeneratedSchemaRunsTwice(final TestSchema random) throws java.sql.SQLException {
        // One connection for the whole test: the gateway's driver opens a WebSocket per connection, and hundreds of
        // handshakes in a row timed out once on a slow runner (daily build, 2026-12-19).
        final SingleConnectionDataSource connection = new SingleConnectionDataSource(random.dataSource()
                .getConnection(), true);
        try {
            run(new JdbcTemplate(connection), random);
        } finally {
            connection.destroy();
        }
    }

    private static void run(final JdbcTemplate jdbc, final TestSchema random) {
        final List<SemanticModel> models = RandomModels.models().sampleStream().limit(MODELS).toList();
        for (int i = 0; i < models.size(); i++) {
            final SemanticModel model = models.get(i);
            dropTheTablesOfThePreviousModel(jdbc, random.schema());
            final SemanticGraphTemplate template = new SemanticGraphTemplate(jdbc, new SemanticGraphTranslator(model,
                    new PostgresqlDatabase(), Optional.of(random.schema()), random.graph() + "_" + i));
            template.createRelationalSchema();
            template.createGraphSchema();
            template.createRelationalSchema();
            template.createGraphSchema();
            for (final Concept concept : model.concepts()) {
                assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema = ?"
                        + " AND table_name = ?", Integer.class, random.schema(), Names.table(concept)))
                        .as("the table of %s in model %d: %s", concept.name(), i, model).isEqualTo(1);
            }
        }
    }

    /** Two models may name a concept alike with other members, so each model starts in an empty schema. */
    private static void dropTheTablesOfThePreviousModel(final JdbcTemplate jdbc, final String schema) {
        for (final String table : jdbc.queryForList("SELECT table_name FROM information_schema.tables"
                + " WHERE table_schema = ?", String.class, schema)) {
            jdbc.execute("DROP TABLE IF EXISTS \"" + schema + "\".\"" + table + "\"");
        }
    }
}
