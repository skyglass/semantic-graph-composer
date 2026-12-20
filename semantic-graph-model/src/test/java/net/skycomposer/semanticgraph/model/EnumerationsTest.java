package net.skycomposer.semanticgraph.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Datatype;

// [utest -> dsn~enumerations-are-attributes-with-allowed-values~1]
class EnumerationsTest {
    private static final Attribute TIER = new Attribute("tier", Datatype.TEXT, false).withValues(List.of("basic",
            "premium"));

    @Test
    void allowsAListedValueNoValueAndAnyValueOfAnAttributeWithoutValues() {
        assertThat(Enumerations.allows(TIER, "basic")).isTrue();
        assertThat(Enumerations.allows(TIER, null)).isTrue();
        assertThat(Enumerations.allows(new Attribute("name", Datatype.TEXT, false), "anything")).isTrue();
    }

    @Test
    void refusesAValueItDoesNotList() {
        assertThat(Enumerations.allows(TIER, "gold")).isFalse();
    }

    @Test
    void comparesNumbersByTheirValue() {
        final Attribute rate = new Attribute("rate", Datatype.DECIMAL, false).withValues(List.of("1.5", "2"));
        assertThat(Enumerations.allows(rate, new BigDecimal("1.50"))).isTrue();
        assertThat(Enumerations.allows(rate, 2)).isTrue();
        assertThat(Enumerations.allows(rate, 3)).isFalse();
    }

    @Test
    void findsAValueListedTwiceOneOfAnotherDatatypeAndAnUnlistedDeprecatedValue() {
        assertThat(Enumerations.problem(Datatype.TEXT, List.of("basic", "basic"), List.of()))
                .hasValueSatisfying(problem -> assertThat(problem).contains("'basic' twice"));
        assertThat(Enumerations.problem(Datatype.INTEGER, List.of("1", "gold"), List.of()))
                .hasValueSatisfying(problem -> assertThat(problem).contains("'gold'", "INTEGER"));
        assertThat(Enumerations.problem(Datatype.TEXT, List.of("basic"), List.of("gold")))
                .hasValueSatisfying(problem -> assertThat(problem).contains("deprecates the value 'gold'"));
        assertThat(Enumerations.problem(Datatype.JSON, List.of("{}"), List.of())).isPresent();
    }

    @Test
    void acceptsValuesOfEveryDatatype() {
        assertThat(Enumerations.problem(Datatype.DATE, List.of("2026-12-20"), List.of())).isEmpty();
        assertThat(Enumerations.problem(Datatype.TIMESTAMP, List.of("2026-12-20T10:00:00Z", "2026-12-20T10:00"),
                List.of())).isEmpty();
        assertThat(Enumerations.problem(Datatype.BOOLEAN, List.of("true", "false"), List.of())).isEmpty();
        assertThat(Enumerations.problem(Datatype.BOOLEAN, List.of("yes"), List.of())).isPresent();
        assertThat(Enumerations.problem(Datatype.UUID, List.of("123e4567-e89b-12d3-a456-426614174000"), List.of()))
                .isEmpty();
        assertThat(Enumerations.problem(Datatype.BIGINT, List.of("12345678901"), List.of())).isEmpty();
    }
}
