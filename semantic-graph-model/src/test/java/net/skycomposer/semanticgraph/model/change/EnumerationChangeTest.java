package net.skycomposer.semanticgraph.model.change;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.ChangeValues;

// [utest -> dsn~enumerations-are-attributes-with-allowed-values~1]
class EnumerationChangeTest {
    @Test
    void refusesLimitingAnAttributeThatTookAnyValue() {
        final ModelChange change = ModelChange.between(model(List.of()), model(List.of("basic", "premium")));
        assertThat(change.refused()).singleElement().asString().startsWith("E-SGR-MIG-9:").contains("Member.tier",
                "rows stored before");
    }

    @Test
    void lettingAnAttributeTakeAnyValueAgainIsCompatible() {
        final ModelChange change = ModelChange.between(model(List.of("basic", "premium")), model(List.of()));
        assertThat(change.safe()).isTrue();
        assertThat(change.kind()).isEqualTo(ChangeKind.COMPATIBLE);
        assertThat(change.steps()).singleElement().isInstanceOf(ChangeValues.class);
    }

    @Test
    void reorderingTheValuesChangesNothing() {
        final ModelChange change = ModelChange.between(model(List.of("basic", "premium")), model(List.of("premium",
                "basic")));
        assertThat(change.steps()).isEmpty();
    }

    private static SemanticModel model(final List<String> tiers) {
        return new SemanticModel("urn:x#", "x", List.of(new Concept("Member", "x.Member", ConceptKind.AGGREGATE, "",
                "", List.of(), new Attribute("memberId", Datatype.TEXT, true), List.of(new Attribute("tier",
                        Datatype.TEXT, false).withValues(tiers)), List.of(), List.of(), false, "")), List.of());
    }
}
