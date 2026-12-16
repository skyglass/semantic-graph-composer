package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a value object: a concept without identity, defined by its attributes and kept inside its owner, as a JSON
 * column and as a property map of the owner's vertex.
 */
@Documented
@org.jmolecules.ddd.annotation.ValueObject
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ValueObject {
    /** @return the concept's name in the semantic model; the simple class name when empty */
    String value() default "";
}
