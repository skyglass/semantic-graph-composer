package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an entity inside an aggregate: a concept with its own identity and lifecycle, reached through its aggregate. It
 * needs exactly one {@link Identity}; it becomes a table and a vertex label.
 */
@Documented
@org.jmolecules.ddd.annotation.Entity
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DomainEntity {
    /** @return the concept's name in the semantic model; the simple class name when empty */
    String value() default "";
}
