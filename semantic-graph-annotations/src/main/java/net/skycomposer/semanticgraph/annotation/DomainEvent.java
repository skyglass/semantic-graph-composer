package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a record or class as a domain event of an aggregate: a fact that happened, with its version. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DomainEvent {
    /** @return the event's name in the semantic model; the simple class name when empty */
    String value() default "";

    /** @return the aggregate the event happened to, annotated with {@link Aggregate} */
    Class<?> aggregate();

    /** @return the event's version, raised when its fields change */
    int version() default 1;
}
