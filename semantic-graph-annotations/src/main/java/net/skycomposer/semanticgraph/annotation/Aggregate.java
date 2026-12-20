package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the root of an aggregate: a concept whose instances are saved and loaded as one unit, in one transaction, and
 * referenced by other aggregates only by their identity (ADR-6). It needs exactly one {@link Identity}; it becomes a
 * table and a vertex label.
 */
@Documented
@org.jmolecules.ddd.annotation.AggregateRoot
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Aggregate {
    /** @return the concept's name in the semantic model; the simple class name when empty */
    String value() default "";

    /**
     * @return whether the aggregate is only inserted, once, and never changed or deleted: a record whose correction is
     *         a new aggregate that names it (ADR-43); it has no {@link AggregateVersion}
     */
    boolean appendOnly() default false;
}
