package net.skycomposer.semanticgraph.test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.owl.TurtleWriter;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.graph.AgeQuery;
import net.skycomposer.semanticgraph.translator.query.GraphQuery;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;
import net.skycomposer.semanticgraph.translator.query.SqlQuery;
import net.skycomposer.semanticgraph.translator.sql.PostgresqlDialect;

/**
 * The generated DDL, Cypher, and OWL of the shop model against their reviewed golden files in
 * {@code src/test/resources/golden/shop} (ADR-32): a change of a generated statement fails here with its difference.
 */
class GeneratedStatementsGoldenTest {
    private static final Path GOLDEN = Path.of("src", "test", "resources", "golden", "shop");
    private static final SemanticModel SHOP = new SemanticModel("urn:semantic-graph:com.example.shop#", "shop", List.of(
            aggregate("Customer", "customerId", List.of(new Attribute("fullName", Datatype.TEXT, true)),
                    List.of(new Relationship("placed", "Order", Cardinality.MANY, "", false, false)), false),
            aggregate("Order", "orderId", List.of(new Attribute("total", Datatype.DECIMAL, false),
                    new Attribute("placedAt", Datatype.TIMESTAMP, true)), List.of(
                            new Relationship("contains", "Product", Cardinality.MANY, "", false, false),
                            new Relationship("shipTo", "Address", Cardinality.ONE, "", false, false)), true),
            aggregate("Product", "productId", List.of(new Attribute("title", Datatype.TEXT, false)), List.of(), false),
            new Concept("Address", "com.example.shop.Address", ConceptKind.VALUE_OBJECT, "", "", List.of(), null,
                    List.of(new Attribute("city", Datatype.TEXT, false)), List.of(), List.of(), false),
            aggregate("Category", "categoryId", List.of(new Attribute("title", Datatype.TEXT, false)),
                    List.of(new Relationship("partOf", "Category", Cardinality.OPTIONAL, "", true, false)), false)),
            List.of());
    private static final SemanticGraphTranslator TRANSLATOR = new SemanticGraphTranslator(SHOP,
            new PostgresqlDialect(), Optional.of("shop"), "shop_graph");
    private static final SemanticQuery PATH = SemanticQuery.from("Customer").where("fullName", "Ada")
            .follow("placed").follow("contains").select("title");

    // [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Test
    void theRelationalSchemaMatchesItsGoldenFile() {
        GoldenFile.assertMatches(GOLDEN.resolve("relational-schema.sql"), statements(TRANSLATOR.relationalSchema()));
    }

    @Test
    void theGraphSchemaMatchesItsGoldenFile() {
        GoldenFile.assertMatches(GOLDEN.resolve("graph-schema.sql"), statements(TRANSLATOR.graphSchema()));
    }

    @Test
    void theSqlOfAPathQueryMatchesItsGoldenFile() {
        final SqlQuery sql = TRANSLATOR.toSql(PATH);
        GoldenFile.assertMatches(GOLDEN.resolve("path-query.sql"), sql.statement() + "\n-- parameters: "
                + sql.parameters());
    }

    @Test
    void theCypherOfAPathQueryMatchesItsGoldenFile() {
        final GraphQuery cypher = TRANSLATOR.toCypher(PATH);
        final AgeQuery age = TRANSLATOR.toAgeSql(PATH);
        GoldenFile.assertMatches(GOLDEN.resolve("path-query.cypher"), cypher.cypher() + "\n// parameters: "
                + cypher.parameters() + "\n// columns: " + cypher.columns() + "\n// through Apache AGE:\n"
                + age.sql() + "\n// parameter map: " + age.parameters().orElse(""));
    }

    @Test
    void theCypherOfATransitiveQueryMatchesItsGoldenFile() {
        GoldenFile.assertMatches(GOLDEN.resolve("transitive-query.cypher"), TRANSLATOR.toCypher(SemanticQuery
                .from("Category").where("title", "Espresso").follow("partOf").select("title")).cypher());
    }

    @Test
    void theOntologyMatchesItsGoldenFile() {
        GoldenFile.assertMatches(GOLDEN.resolve("ontology.ttl"), TurtleWriter.write(SHOP));
    }

    private static String statements(final List<String> statements) {
        return String.join(";\n", statements) + ";";
    }

    private static Concept aggregate(final String name, final String identity, final List<Attribute> attributes,
            final List<Relationship> relations, final boolean asynchronous) {
        return new Concept(name, "com.example.shop." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), attributes, relations, List.of(), asynchronous);
    }
}
