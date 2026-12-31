package net.skycomposer.semanticgraph.opencypher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.PathLength;
import net.skycomposer.semanticgraph.model.query.QueryLanguages;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;

/** The subset of openCypher beyond its scenarios (answer-graph-queries-in-a-subset-of-opencypher). */
class OpenCypherLanguageTest {
    private static final SemanticModel MODEL = new SemanticModel("urn:test#", "test", List.of(
            new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(),
                    new Attribute("customerId", Datatype.TEXT, true), List.of(new Attribute("fullName", Datatype.TEXT,
                            false), new Attribute("age", Datatype.INTEGER, false)),
                    List.of(new Relationship("owns", "Account", Cardinality.MANY, "", false, false)), List.of(), false),
            new Concept("Account", "x.Account", ConceptKind.AGGREGATE, "", "", List.of(),
                    new Attribute("accountNumber", Datatype.TEXT, true), List.of(),
                    List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", true, false)), List.of(), false)),
            List.of());
    private final OpenCypherLanguage language = new OpenCypherLanguage();

    // [utest -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    @Test
    void parsesFiltersOfAnInlineMapAndOfWhereWithLiteralsAndParameters() {
        final SemanticQuery query = this.language.parse(MODEL, "MATCH (c:Customer {fullName: 'Ada'})-[:owns]->(a:Account)"
                + " WHERE c.age = 36 AND c.customerId = $id RETURN DISTINCT a.accountNumber", Map.of("id", "c1"));
        assertThat(query.steps().getFirst().filters()).extracting(SemanticQuery.Filter::attribute,
                SemanticQuery.Filter::value).containsExactly(org.assertj.core.groups.Tuple.tuple("fullName", "Ada"),
                        org.assertj.core.groups.Tuple.tuple("age", 36L),
                        org.assertj.core.groups.Tuple.tuple("customerId", "c1"));
        assertThat(query.steps().get(1).relation()).isEqualTo("owns");
        assertThat(query.steps().get(1).length()).isEqualTo(PathLength.one());
        assertThat(query.selected()).containsExactly("accountNumber");
    }

    @Test
    void parsesAPathOfAnyLengthAfterAStep() {
        final SemanticQuery query = this.language.parse(MODEL, "MATCH (c:Customer)-[:owns]->(a:Account)-[:paidTo*1..]->"
                + "(b:Account) RETURN DISTINCT b.accountNumber", Map.of());
        assertThat(query.steps()).extracting(SemanticQuery.Step::length).containsExactly(null,
                PathLength.one(), PathLength.anyNumber());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
        "MATCH (a:Account)<-[:paidTo]-(b:Account) RETURN DISTINCT b.accountNumber; E-SGR-TRN-11; to the left",
        "MATCH (a:Account {accountNumber: $missing}) RETURN DISTINCT a.accountNumber; E-SGR-TRN-13; missing",
        "MATCH (c:Customer)-[:owns]->(b:Customer) RETURN DISTINCT b.fullName; E-SGR-TRN-14; Account",
        "MATCH (a:Account) RETURN DISTINCT a; E-SGR-TRN-8; whole node",
        "MATCH (a:Account:Customer) RETURN DISTINCT a.accountNumber; E-SGR-TRN-8; two labels",
        "MATCH (a:Account)-[:paidTo]->(b:Account {accountNumber: 'a2'}) RETURN DISTINCT b.accountNumber; E-SGR-TRN-8; a filter on b",
        "MATCH (a:Account) WHERE a.accountNumber = 'a1' OR a.accountNumber = 'a2' RETURN DISTINCT a.accountNumber; E-SGR-TRN-8; OR",
        "MATCH (a:Account) WHERE a.accountNumber <> 'a1' RETURN DISTINCT a.accountNumber; E-SGR-TRN-8; <>",
        "MATCH (a:Account) MATCH (b:Account) RETURN DISTINCT b.accountNumber; E-SGR-TRN-8; exactly one MATCH",
        "MATCH (a:Account)-[:paidTo|owns]->(b:Account) RETURN DISTINCT b.accountNumber; E-SGR-TRN-8; one type",
        "MATCH (a:Account) WITH a RETURN DISTINCT a.accountNumber; E-SGR-TRN-8; WITH",
        "MATCH (a:Account) RETURN DISTINCT a.accountNumber SKIP 1; E-SGR-TRN-8; SKIP",
        "MATCH (c:Client) RETURN DISTINCT c.fullName; E-SGR-TRN-1; Client",
        "MATCH (a:Account RETURN DISTINCT a.accountNumber; E-SGR-TRN-15; openCypher",
        "MATCH (a:Account) RETURN DISTINCT a.accountNumber AS number; E-SGR-TRN-8; the alias number",
        "MERGE (a:Account {accountNumber: 'a1'}); E-SGR-TRN-8; MERGE",
        "MATCH (a:Account) SET a.accountNumber = 'a2'; E-SGR-TRN-8; SET",
        "MATCH (a:Account) DELETE a; E-SGR-TRN-8; DELETE",
        "MATCH (a:Account) RETURN DISTINCT a.accountNumber LIMIT 1; E-SGR-TRN-8; LIMIT",
        "MATCH (c:Customer)-[:sent]->(a:Account) RETURN DISTINCT a.accountNumber; E-SGR-TRN-3; sent"})
    void refusesWithItsErrorAndNamesWhatItRefuses(final String text, final String code, final String named) {
        assertThatThrownBy(() -> this.language.parse(MODEL, text, Map.of())).isInstanceOf(SemanticGraphException.class)
                .hasMessageStartingWith(code + ": ").hasMessageContaining(named).hasMessageContaining("Mitigation");
    }

    @Test
    void isFoundByItsNameAndAnUnknownLanguageIsRefused() {
        assertThat(QueryLanguages.named("opencypher", getClass().getClassLoader()).name()).isEqualTo("openCypher");
        assertThatThrownBy(() -> QueryLanguages.named("SPARQL", getClass().getClassLoader()))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-TRN-12: ")
                .hasMessageContaining("openCypher");
    }
}
