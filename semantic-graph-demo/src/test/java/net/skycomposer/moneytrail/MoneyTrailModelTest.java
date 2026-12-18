package net.skycomposer.moneytrail;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;
import net.skycomposer.semanticgraph.model.SemanticModelValidator;

/** The annotated model of Money Trail compiles into a valid semantic model and its ontology. */
class MoneyTrailModelTest {
    @Test
    void compilesIntoAValidSemanticModel() throws IOException {
        final SemanticModel model = SemanticModelJson.read(resource(SemanticModel.RESOURCE));

        assertThat(SemanticModelValidator.validate(model)).isEmpty();
        assertThat(model.namespace()).isEqualTo("https://money-trail.example/ontology#");
        assertThat(model.concepts()).extracting(concept -> concept.name())
                .contains("Customer", "Account", "BusinessAccount", "Transfer");
        assertThat(model.requireConcept("BusinessAccount").kind()).isEqualTo(ConceptKind.CONCEPT);
        assertThat(model.requireConcept("BusinessAccount").broader()).containsExactly("Account");
        assertThat(model.requireConcept("Customer").relation("coOwnerOf").orElseThrow().symmetric()).isTrue();
        assertThat(model.requireConcept("Transfer").asynchronousWrites()).isTrue();
        assertThat(model.requireConcept("Transfer").relation("source").orElseThrow().cardinality())
                .isEqualTo(Cardinality.ONE);
        assertThat(model.requireConcept("Transfer").rules()).singleElement()
                .satisfies(rule -> assertThat(rule.id()).isEqualTo("dom~money-trail.transfer-ring~1"));
        assertThat(model.events()).extracting(event -> event.name() + " of " + event.aggregate())
                .containsExactlyInAnyOrder("MoneyTransferred of Transfer", "AccountClosed of Account");
    }

    @Test
    void compilesIntoAnOntology() throws IOException {
        assertThat(resource(SemanticModel.ONTOLOGY_RESOURCE))
                .contains("@prefix mt: <https://money-trail.example/ontology#> .")
                .contains("mt:BusinessAccount a owl:Class")
                .contains("owl:SymmetricProperty");
    }

    private static String resource(final String name) throws IOException {
        try (InputStream in = MoneyTrailModelTest.class.getClassLoader().getResourceAsStream(name)) {
            assertThat(in).as(name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
