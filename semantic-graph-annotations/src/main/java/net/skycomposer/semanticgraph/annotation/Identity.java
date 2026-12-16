package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks the one field that identifies an aggregate or an entity; its type is a {@link Datatype}. */
@Documented
@org.jmolecules.ddd.annotation.Identity
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Identity {
    /** @return the attribute's name in the semantic model; the field name when empty */
    String value() default "";
}
