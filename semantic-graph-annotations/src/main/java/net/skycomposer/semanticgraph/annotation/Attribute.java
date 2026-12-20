package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a field as an attribute of its concept: a value of a {@link Datatype}, a column, and a vertex property. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Attribute {
    /** @return the attribute's name in the semantic model; the field name when empty */
    String value() default "";

    /** @return the attribute's datatype; inferred from the Java type when {@link Datatype#INFERRED} */
    Datatype type() default Datatype.INFERRED;

    /** @return whether every instance of the concept has a value */
    boolean required() default false;

    /**
     * @return the attribute that replaces this one, when it is {@link Deprecated deprecated for removal}: the migration
     *         copies its values into the successor's column; empty when it has no successor
     */
    String replacedBy() default "";

    /**
     * @return the only values the attribute may take, as literals of its datatype, such as {@code {"basic",
     *         "premium"}}; empty when any value of the datatype is allowed (an enumeration, ADR-44)
     */
    String[] values() default {};

    /**
     * @return the allowed values that are deprecated for removal in a later release; each one is also in
     *         {@link #values()}
     */
    String[] deprecatedValues() default {};
}
