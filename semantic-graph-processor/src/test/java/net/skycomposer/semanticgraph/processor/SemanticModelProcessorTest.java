package net.skycomposer.semanticgraph.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;

// [utest -> dsn~semantic-model-compiled-at-build-time~1]
class SemanticModelProcessorTest {
    private static final String IMPORTS = "import java.util.*;\nimport net.skycomposer.semanticgraph.annotation.*;\n";

    @Test
    void readsTheOntologyKindsRulesEventsAndInheritedFields() {
        final ProcessorCompilation.Result result = ProcessorCompilation.compile(Map.of(
                "com.example.shop.package-info", "@net.skycomposer.semanticgraph.annotation.Ontology("
                        + "namespace = \"https://shop.example/ontology\", prefix = \"shop\")\npackage com.example.shop;\n",
                "com.example.shop.OrderBase", "package com.example.shop;\n" + IMPORTS
                        + "public abstract class OrderBase {\n  @Identity java.util.UUID orderId;\n"
                        + "  @Attribute(required = true) java.time.Instant placedAt;\n  @AggregateVersion long version;\n}\n",
                "com.example.shop.Order", "package com.example.shop;\n" + IMPORTS
                        + "@Aggregate @AsynchronousWrites @Rule(id = \"dom~order-total~1\", statement = \"A total is positive\")\n"
                        + "public class Order extends OrderBase {\n  @Relation(cardinality = Cardinality.ONE) Address shipTo;\n"
                        + "  @Relation Set<Line> lines;\n  @Attribute(type = Datatype.JSON) Map<String, String> tags;\n}\n",
                "com.example.shop.Line", "package com.example.shop;\n" + IMPORTS
                        + "@DomainEntity public class Line {\n  @Identity long lineId;\n  @Attribute int quantity;\n}\n",
                "com.example.shop.Address", "package com.example.shop;\n" + IMPORTS
                        + "@ValueObject(\"PostalAddress\") public record Address(@Attribute String city) {}\n",
                "com.example.shop.OrderPlaced", "package com.example.shop;\n" + IMPORTS
                        + "@DomainEvent(aggregate = Order.class, version = 2) public record OrderPlaced(String orderId, "
                        + "java.math.BigDecimal total, @RecordedAt java.time.Instant placedAt) {}\n"));

        assertThat(result.errors()).isEmpty();
        final SemanticModel model = SemanticModelJson.read(result.model().orElseThrow());
        assertThat(model.namespace()).isEqualTo("https://shop.example/ontology#");
        final Concept order = model.requireConcept("Order");
        assertThat(order.identity().type()).isEqualTo(Datatype.UUID);
        assertThat(order.attribute("placedAt").orElseThrow().required()).isTrue();
        assertThat(order.attribute("tags").orElseThrow().type()).isEqualTo(Datatype.JSON);
        assertThat(order.relation("shipTo").orElseThrow().target()).isEqualTo("PostalAddress");
        assertThat(order.relation("shipTo").orElseThrow().cardinality()).isEqualTo(Cardinality.ONE);
        assertThat(order.relation("lines").orElseThrow().cardinality()).isEqualTo(Cardinality.MANY);
        assertThat(order.asynchronousWrites()).isTrue();
        assertThat(order.version()).isEqualTo("version");
        assertThat(order.versionAttribute().orElseThrow().type()).isEqualTo(Datatype.BIGINT);
        assertThat(order.rules()).singleElement().satisfies(rule -> assertThat(rule.id()).isEqualTo("dom~order-total~1"));
        assertThat(model.requireConcept("Line").kind()).isEqualTo(ConceptKind.ENTITY);
        assertThat(model.requireConcept("PostalAddress").kind()).isEqualTo(ConceptKind.VALUE_OBJECT);
        assertThat(model.events()).singleElement().satisfies(event -> {
            assertThat(event.aggregate()).isEqualTo("Order");
            assertThat(event.version()).isEqualTo(2);
            assertThat(event.fields()).hasSize(3);
        });
        assertThat(result.ontology().orElseThrow()).contains("@prefix shop: <https://shop.example/ontology#> .");
    }

    @Test
    void refusesTwoKindsAtOnceAnUnknownTypeAndAsynchronousWritesOfAnEntity() {
        final ProcessorCompilation.Result result = ProcessorCompilation.compile(Map.of(
                "com.example.shop.Both", "package com.example.shop;\n" + IMPORTS
                        + "@Aggregate @ValueObject public class Both {\n  @Identity String id;\n}\n",
                "com.example.shop.Note", "package com.example.shop;\n" + IMPORTS
                        + "@AsynchronousWrites @DomainEntity public class Note {\n  @Identity String id;\n"
                        + "  @Attribute StringBuilder text;\n}\n"));

        assertThat(result.succeeded()).isFalse();
        assertThat(result.model()).isEmpty();
        assertThat(result.errors()).anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-1: ").contains("Both"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-2: ").contains("Note.text",
                        "java.lang.StringBuilder", "@Attribute(type = ...)"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-4: ").contains("Note"));
    }

    @Test
    void writesNothingWithoutAnnotatedClasses() {
        final ProcessorCompilation.Result result = ProcessorCompilation.compile(
                Map.of("com.example.Plain", "package com.example;\npublic class Plain {}\n"));

        assertThat(result.succeeded()).isTrue();
        assertThat(result.model()).isEmpty();
    }

    // [utest -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    @Test
    void readsMembersDeprecatedForRemovalWithTheirSuccessorIntoTheModelAndTheOntology() {
        final ProcessorCompilation.Result result = ProcessorCompilation.compile(Map.of(
                "com.example.shop.Customer", "package com.example.shop;\n" + IMPORTS
                        + "@Aggregate public class Customer {\n  @Identity String customerId;\n"
                        + "  @Deprecated(since = \"2\", forRemoval = true) @Attribute(replacedBy = \"fullName\") String name;\n"
                        + "  @Attribute String fullName;\n  @Deprecated @Attribute String nickname;\n"
                        + "  @Deprecated(forRemoval = true) @Relation(replacedBy = \"contacts\") Set<Customer> friends;\n"
                        + "  @Relation Set<Customer> contacts;\n}\n"));

        assertThat(result.errors()).isEmpty();
        final String json = result.model().orElseThrow();
        final Concept customer = SemanticModelJson.read(json).requireConcept("Customer");
        assertThat(customer.attribute("name").orElseThrow()).satisfies(name -> {
            assertThat(name.deprecated()).isTrue();
            assertThat(name.deprecatedSince()).isEqualTo("2");
            assertThat(name.replacedBy()).isEqualTo("fullName");
        });
        assertThat(customer.attribute("nickname").orElseThrow().deprecated()).isFalse();
        assertThat(customer.attribute("fullName").orElseThrow().deprecated()).isFalse();
        assertThat(customer.relation("friends").orElseThrow()).satisfies(friends -> {
            assertThat(friends.deprecatedSince()).isEqualTo("unspecified");
            assertThat(friends.replacedBy()).isEqualTo("contacts");
        });
        assertThat(customer.relation("contacts").orElseThrow().deprecated()).isFalse();
        assertThat(json.split("deprecatedSince", -1)).hasSize(3);
        assertThat(result.ontology().orElseThrow()).contains("owl:deprecated true");
    }

    // [utest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Test
    void refusesAnAsynchronousAggregateWithoutAVersionAndAVersionThatIsNoLongOrNoAggregates() {
        final ProcessorCompilation.Result result = ProcessorCompilation.compile(Map.of(
                "com.example.Payment", "package com.example;\n" + IMPORTS
                        + "@Aggregate @AsynchronousWrites public class Payment {\n  @Identity String paymentId;\n}\n",
                "com.example.Refund", "package com.example;\n" + IMPORTS
                        + "@Aggregate public class Refund {\n  @Identity String refundId;\n"
                        + "  @AggregateVersion int version;\n}\n",
                "com.example.Twice", "package com.example;\n" + IMPORTS
                        + "@Aggregate public class Twice {\n  @Identity String twiceId;\n"
                        + "  @AggregateVersion long version;\n  @AggregateVersion Long other;\n}\n",
                "com.example.Line", "package com.example;\n" + IMPORTS
                        + "@DomainEntity public class Line {\n  @Identity String lineId;\n"
                        + "  @AggregateVersion long version;\n}\n"));

        assertThat(result.errors()).anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-11: ")
                .contains("com.example.Payment", "@AggregateVersion"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-12: ").contains("Refund.version",
                        "no long"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-12: ").contains("Twice.other",
                        "second version"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-12: ").contains("com.example.Line",
                        "no aggregate"));
    }

    // [utest -> dsn~events-recorded-with-their-change~1]
    @Test
    void refusesAnEventWithoutExactlyOneRecordingTimeThatIsAnInstant() {
        final String order = "package com.example;\n" + IMPORTS + "@Aggregate public class Order {\n"
                + "  @Identity String orderId;\n  @AggregateVersion long version;\n}\n";
        final ProcessorCompilation.Result result = ProcessorCompilation.compile(Map.of(
                "com.example.Order", order,
                "com.example.OrderPlaced", "package com.example;\n" + IMPORTS
                        + "@DomainEvent(aggregate = Order.class) public record OrderPlaced(String orderId) {}\n",
                "com.example.OrderShipped", "package com.example;\n" + IMPORTS
                        + "@DomainEvent(aggregate = Order.class) public record OrderShipped(@RecordedAt String at) {}\n",
                "com.example.OrderPaid", "package com.example;\n" + IMPORTS
                        + "@DomainEvent(aggregate = Order.class) public record OrderPaid(@RecordedAt java.time.Instant a, "
                        + "@RecordedAt java.time.Instant b) {}\n"));

        assertThat(result.errors()).anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-13: ")
                .contains("com.example.OrderPlaced", "0 fields annotated with @RecordedAt"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-13: ").contains("com.example.OrderShipped",
                        "no Instant"))
                .anySatisfy(error -> assertThat(error).startsWith("E-SGR-PROC-13: ").contains("com.example.OrderPaid",
                        "2 fields"));
    }
}
