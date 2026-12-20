package net.skycomposer.semanticgraph.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.skycomposer.semanticgraph.annotation.Datatype;

/** The checks of an enumeration: an attribute's allowed values (ADR-44). */
// [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
public final class Enumerations {
    private Enumerations() {
    }

    /**
     * Finds what is wrong with an attribute's allowed values: a value listed twice, a value that does not fit the
     * datatype, or a deprecated value that is not allowed.
     *
     * @param type             the attribute's datatype
     * @param values           its allowed values
     * @param deprecatedValues its deprecated values
     * @return the first wrong value and why, or empty when the list is right
     */
    public static Optional<String> problem(final Datatype type, final List<String> values,
            final List<String> deprecatedValues) {
        final Set<String> seen = new HashSet<>();
        for (final String value : values) {
            if (!seen.add(value)) {
                return Optional.of("lists the value '" + value + "' twice");
            }
            if (!fits(type, value)) {
                return Optional.of("lists the value '" + value + "', which is no " + type);
            }
        }
        if (type == Datatype.JSON && !values.isEmpty()) {
            return Optional.of("lists values of the datatype JSON, which has no literals to compare");
        }
        for (final String value : deprecatedValues) {
            if (!seen.contains(value)) {
                return Optional.of("deprecates the value '" + value + "', which it does not list");
            }
        }
        return Optional.empty();
    }

    /**
     * @param type  a datatype
     * @param value a literal
     * @return whether the literal is a value of the datatype
     */
    public static boolean fits(final Datatype type, final String value) {
        try {
            switch (type) {
                case INTEGER -> Integer.parseInt(value);
                case BIGINT -> Long.parseLong(value);
                case DECIMAL, DOUBLE -> new BigDecimal(value);
                case BOOLEAN -> {
                    if (!"true".equals(value) && !"false".equals(value)) {
                        return false;
                    }
                }
                case DATE -> LocalDate.parse(value);
                case TIMESTAMP -> timestamp(value);
                case UUID -> java.util.UUID.fromString(value);
                default -> {
                    // TEXT takes every literal; JSON is refused by problem(...)
                }
            }
            return true;
        } catch (final IllegalArgumentException | DateTimeParseException exception) {
            return false;
        }
    }

    /**
     * @param attribute an attribute
     * @param value     a value an aggregate holds; null when it has none
     * @return whether the attribute allows it: any value when it is no enumeration, and none (null), whose presence
     *         {@code required} decides; numbers compare by their value, so 1.50 is the allowed 1.5
     */
    public static boolean allows(final Attribute attribute, final Object value) {
        if (!attribute.enumerated() || value == null) {
            return true;
        }
        if (value instanceof final Number number) {
            final BigDecimal given = new BigDecimal(number.toString());
            return attribute.values().stream().anyMatch(allowed -> given.compareTo(new BigDecimal(allowed)) == 0);
        }
        return attribute.values().contains(String.valueOf(value));
    }

    private static void timestamp(final String value) {
        try {
            Instant.parse(value);
        } catch (final DateTimeParseException exception) {
            LocalDateTime.parse(value);
        }
    }
}
