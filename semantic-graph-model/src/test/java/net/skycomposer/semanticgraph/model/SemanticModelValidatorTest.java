package net.skycomposer.semanticgraph.model;

import static net.skycomposer.semanticgraph.model.TestModels.aggregate;
import static net.skycomposer.semanticgraph.model.TestModels.many;
import static net.skycomposer.semanticgraph.model.TestModels.model;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

// [utest -> dsn~semantic-model-compiled-at-build-time~1]
class SemanticModelValidatorTest {
    @Test
    void acceptsAValidModelAndKeepsItThroughJson() {
        final SemanticModel model = model(aggregate("Customer", "customerId", List.of(many("placed", "Order", "placedBy"))),
                aggregate("Order", "orderId", List.of()));

        assertThat(SemanticModelValidator.validate(model)).isEmpty();
        assertThat(SemanticModelJson.read(SemanticModelJson.write(model))).isEqualTo(model);
    }

    @Test
    void refusesDuplicateNamesUnknownTargetsAndInversesDeclaredTwice() {
        final SemanticModel model = model(aggregate("Customer", "customerId", List.of(many("placed", "Order", "placedBy"),
                many("likes", "Brand", ""))), aggregate("Order", "orderId", List.of(many("placedBy", "Customer", ""))),
                aggregate("Order", "orderId", List.of()));

        assertThat(SemanticModelValidator.validate(model)).anySatisfy(e -> assertThat(e).startsWith("E-SGR-MOD-1: "))
                .anySatisfy(e -> assertThat(e).startsWith("E-SGR-MOD-3: ").contains("Customer.likes", "Brand"))
                .anySatisfy(e -> assertThat(e).startsWith("E-SGR-MOD-8: ").contains("Customer.placed", "placedBy"));
    }

    @Test
    void refusesACycleInTheTaxonomy() {
        final Concept a = new Concept("A", "x.A", ConceptKind.CONCEPT, "", "", List.of("B"), null, List.of(), List.of(),
                List.of(), false);
        final Concept b = new Concept("B", "x.B", ConceptKind.CONCEPT, "", "", List.of("A"), null, List.of(), List.of(),
                List.of(), false);

        assertThat(SemanticModelValidator.validate(model(a, b))).anySatisfy(e -> assertThat(e).startsWith("E-SGR-MOD-5: "));
    }

    @Test
    void loadsAnEmptyModelFromAClassPathWithoutOne() {
        assertThat(SemanticModels.load(new ClassLoader(null) {
        }).concepts()).isEmpty();
    }

    // [utest -> dsn~events-recorded-with-their-change~1]
    @Test
    void refusesAnEventOfAnAggregateWithoutAVersion() {
        final SemanticModel order = model(aggregate("Order", "orderId", List.of()));
        final SemanticModel model = new SemanticModel(order.namespace(), order.prefix(), order.concepts(), List.of(
                new EventType("OrderPlaced", "x.OrderPlaced", "Order", 1, List.of())));

        assertThat(SemanticModelValidator.validate(model)).singleElement().asString().startsWith("E-SGR-MOD-11: ")
                .contains("x.OrderPlaced", "'Order'", "no aggregate version");
    }
}
