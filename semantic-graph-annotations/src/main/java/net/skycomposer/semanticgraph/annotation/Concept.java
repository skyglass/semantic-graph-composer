package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Describes a concept for domain experts: its label, its definition, and the broader concepts it is a kind of (its
 * place in the taxonomy). On an {@link Aggregate}, a {@link DomainEntity}, or a {@link ValueObject} it adds this
 * description; alone, it marks a concept of the taxonomy that has no storage of its own.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Concept {
    /** @return the concept's name in the semantic model; the simple class name when empty */
    String value() default "";

    /** @return the human-readable label; the concept's name when empty */
    String label() default "";

    /** @return the definition of the concept, in the words of the domain experts */
    String definition() default "";

    /** @return the broader concepts this concept is a kind of, each annotated as a concept itself */
    Class<?>[] broader() default {};
}
