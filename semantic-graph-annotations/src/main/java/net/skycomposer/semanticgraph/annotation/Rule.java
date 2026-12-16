package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.annotation.Repeatable;

/**
 * Records a business rule of a concept in the semantic model and the ontology, with the OpenFastTrace domain item that
 * specifies it (for example {@code dom~customer-credit-limit~1}).
 */
@Documented
@Repeatable(Rules.class)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Rule {
    /** @return the trace ID of the rule's specification */
    String id();

    /** @return the rule in the words of the domain experts */
    String statement();
}
