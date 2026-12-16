package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelValidator;
import net.skycomposer.semanticgraph.model.owl.TurtleWriter;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.graph.AgeQuery;
import net.skycomposer.semanticgraph.translator.query.GraphQuery;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;
import net.skycomposer.semanticgraph.translator.query.SqlQuery;
import net.skycomposer.semanticgraph.translator.sql.PostgresqlDialect;

/**
 * Properties of the generated statements over a thousand random semantic models each (ADR-32). That every generated
 * schema runs twice is proven through the real gateway, in {@code RandomSchemasThroughTheGatewayIT}.
 */
class GeneratedStatementsPropertyTest {
    /** A character no generated statement contains, so a value that escapes its parameter shows. */
    private static final String MARK = "§";

    // [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Property(tries = 1000)
    void theSameModelAlwaysGeneratesTheSameStatements(@ForAll("models") final SemanticModel model) {
        assertThat(SemanticModelValidator.validate(model)).isEmpty();
        final SemanticGraphTranslator first = translator(model);
        final SemanticGraphTranslator second = translator(new SemanticModel(model.namespace(), model.prefix(),
                model.concepts(), model.events()));

        assertThat(second.relationalSchema()).isEqualTo(first.relationalSchema());
        assertThat(second.graphSchema()).isEqualTo(first.graphSchema());
        assertThat(TurtleWriter.write(model)).isEqualTo(TurtleWriter.write(model));
    }

    // [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Property(tries = 1000)
    void noValueEscapesItsParameter(@ForAll("models") final SemanticModel model, @ForAll final String text) {
        final String value = MARK + text;
        final Concept concept = model.concepts().getFirst();
        final SemanticQuery query = SemanticQuery.from(concept.name()).where(concept.identity().name(), value);
        final SemanticGraphTranslator translator = translator(model);

        final SqlQuery sql = translator.toSql(query);
        final GraphQuery cypher = translator.toCypher(query);
        final AgeQuery age = translator.toAgeSql(query);

        assertThat(sql.statement()).doesNotContain(MARK);
        assertThat(sql.parameters()).containsExactly(value);
        assertThat(cypher.cypher()).doesNotContain(MARK);
        assertThat(cypher.parameters()).containsValue(value);
        assertThat(age.sql()).doesNotContain(MARK);
        assertThat(age.parameters()).isPresent();
    }

    @Provide
    Arbitrary<SemanticModel> models() {
        return RandomModels.models();
    }

    private static SemanticGraphTranslator translator(final SemanticModel model) {
        return new SemanticGraphTranslator(model, new PostgresqlDialect(), Optional.of("random"), "random_graph");
    }
}
