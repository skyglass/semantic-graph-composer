package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field as a relationship from its concept to another concept: a reference column or a link table, and an
 * edge of the graph. The target is the field's type, or the element type of a collection.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Relation {
    /** @return the relationship's name in the semantic model, a verb phrase such as {@code placed}; the field name when empty */
    String value() default "";

    /** @return the name of the same relationship read from the target, such as {@code placedBy}; none when empty */
    String inverse() default "";

    /** @return how many targets one source has; {@link Cardinality#MANY} for a collection, otherwise {@link Cardinality#OPTIONAL} */
    Cardinality cardinality() default Cardinality.INFERRED;

    /** @return whether the relationship holds along a chain: a part of a part is a part */
    boolean transitive() default false;

    /** @return whether the relationship holds in both directions */
    boolean symmetric() default false;

    /**
     * @return the relationship or attribute that replaces this one, when it is {@link Deprecated deprecated for
     *         removal}; empty when it has no successor
     */
    String replacedBy() default "";
}
