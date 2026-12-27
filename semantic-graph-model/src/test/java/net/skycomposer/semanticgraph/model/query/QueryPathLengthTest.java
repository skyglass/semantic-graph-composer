package net.skycomposer.semanticgraph.model.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;

/** The length of a step as {@code QueryPath} resolves it (follow-transitive-relationships-with-recursive-sql). */
class QueryPathLengthTest {
    private static final SemanticModel MODEL = new SemanticModel("urn:test#", "test", List.of(new Concept("Account",
            "x.Account", ConceptKind.AGGREGATE, "", "", List.of(), new Attribute("accountNumber", Datatype.TEXT, true),
            List.of(), List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", false, false),
                    new Relationship("partOf", "Account", Cardinality.OPTIONAL, "", true, false)),
            List.of(), false)), List.of());

    // [utest -> dsn~one-semantic-query-two-translations~1]
    @Test
    void aStepIsOneUnlessItsRelationshipIsTransitiveOrALengthIsGiven() {
        final SemanticQuery start = SemanticQuery.from("Account");
        assertThat(QueryPath.resolve(MODEL, start.follow("paidTo")).steps().get(1).length()).isEqualTo(PathLength.one());
        assertThat(QueryPath.resolve(MODEL, start.follow("partOf")).steps().get(1).length())
                .isEqualTo(PathLength.anyNumber());
        assertThat(QueryPath.resolve(MODEL, start.follow("paidTo", PathLength.between(1, 4))).steps().get(1).length())
                .isEqualTo(PathLength.between(1, 4));
        assertThat(QueryPath.resolve(MODEL, start).steps().getFirst().length()).isEqualTo(PathLength.one());
    }

    @Test
    void refusesAPathFromMoreThanOneStepAndAMaximumBelowItsMinimum() {
        final SemanticQuery start = SemanticQuery.from("Account");
        assertThatThrownBy(() -> QueryPath.resolve(MODEL, start.follow("paidTo", PathLength.between(2, 4))))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-TRN-6: ")
                .hasMessageContaining("Account.paidTo");
        assertThatThrownBy(() -> QueryPath.resolve(MODEL, start.follow("paidTo", PathLength.between(1, 0))))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-TRN-7: ");
    }

    @Test
    void namesItsLength() {
        assertThat(PathLength.one()).hasToString("1");
        assertThat(PathLength.anyNumber()).hasToString("1..");
        assertThat(PathLength.between(1, 3)).hasToString("1..3");
        assertThat(PathLength.one().isOne()).isTrue();
        assertThat(PathLength.anyNumber().isUnbounded()).isTrue();
        assertThat(PathLength.between(1, 3).isUnbounded()).isFalse();
    }

    @Test
    void keepsTheLengthOfAStepWhenItIsFiltered() {
        final SemanticQuery query = SemanticQuery.from("Account").follow("paidTo", PathLength.anyNumber())
                .where("accountNumber", "a1");
        assertThat(query.steps().get(1).length()).isEqualTo(PathLength.anyNumber());
    }
}
