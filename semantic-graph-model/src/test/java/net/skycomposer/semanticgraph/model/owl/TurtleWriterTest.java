package net.skycomposer.semanticgraph.model.owl;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.BusinessRule;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

// [utest -> dsn~ontology-published-as-owl-turtle~1]
class TurtleWriterTest {
    @Test
    void writesClassesPropertiesCharacteristicsRulesAndEvents() {
        final Concept category = new Concept("Category", "x.Category", ConceptKind.AGGREGATE, "Product category",
                "A \"group\" of products", List.of(), new Attribute("categoryId", Datatype.UUID, true),
                List.of(new Attribute("title", Datatype.TEXT, true)),
                List.of(new Relationship("partOf", "Category", Cardinality.OPTIONAL, "", true, false)),
                List.of(new BusinessRule("dom~category-depth~1", "A category is at most five levels deep")), false);
        final SemanticModel model = new SemanticModel("https://shop.example/ontology#", "shop", List.of(category),
                List.of(new EventType("CategoryRenamed", "x.CategoryRenamed", "Category", 2, List.of())));

        final String turtle = TurtleWriter.write(model);

        assertThat(turtle).contains("@prefix shop: <https://shop.example/ontology#> .",
                "<https://shop.example/ontology> a owl:Ontology .",
                "shop:Category a owl:Class ;\n    rdfs:label \"Product category\" ;\n"
                        + "    skos:definition \"A \\\"group\\\" of products\" ;\n    sg:kind sg:Aggregate ;\n"
                        + "    sg:rule \"dom~category-depth~1: A category is at most five levels deep\" .",
                "shop:Category.categoryId a owl:DatatypeProperty, owl:FunctionalProperty",
                "shop:Category.title a owl:DatatypeProperty ;", "sg:required true",
                "shop:Category.partOf a owl:ObjectProperty, owl:FunctionalProperty, owl:TransitiveProperty",
                "shop:CategoryRenamed a owl:Class ;\n    rdfs:subClassOf sg:DomainEvent ;\n"
                        + "    sg:aggregate shop:Category ;\n    sg:version 2 .");
    }

    // [utest -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    @Test
    void marksMembersDeprecatedForRemovalWithTheirVersionAndSuccessor() {
        final Concept customer = new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("customerId", Datatype.TEXT, true), List.of(new Attribute("name", Datatype.TEXT, false,
                        "2", "fullName"), new Attribute("fullName", Datatype.TEXT, false)),
                List.of(new Relationship("knows", "Customer", Cardinality.MANY, "", false, false, "3", "")), List.of(),
                false);

        final String turtle = TurtleWriter.write(new SemanticModel("https://shop.example/ontology#", "shop",
                List.of(customer), List.of()));

        assertThat(turtle).contains("shop:Customer.name a owl:DatatypeProperty ;\n    rdfs:label \"name\" ;\n"
                + "    rdfs:domain shop:Customer ;\n    rdfs:range xsd:string ;\n    owl:deprecated true ;\n"
                + "    sg:deprecatedSince \"2\" ;\n    sg:replacedBy shop:Customer.fullName .",
                "sg:cardinality sg:MANY ;\n    owl:deprecated true ;\n    sg:deprecatedSince \"3\" .")
                .containsOnlyOnce("owl:deprecated true ;\n    sg:deprecatedSince \"2\"");
        assertThat(turtle.split("owl:deprecated", -1)).hasSize(3);
    }
}
