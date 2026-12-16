package net.skycomposer.semanticgraph.translator.violation;

import org.springframework.jdbc.core.JdbcTemplate;

/** A core class that breaks ADR-17, only to show that the architecture rule fails it. */
public final class SpringInTheTranslator {
    private SpringInTheTranslator() {
    }

    /** @return the class of Spring's template, which the core must never name */
    public static Class<?> template() {
        return JdbcTemplate.class;
    }
}
