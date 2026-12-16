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
}
