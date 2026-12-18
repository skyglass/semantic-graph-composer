package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the list of an aggregate that holds the domain events registered for its next change: the repository's save or
 * delete writes them in the change's transaction and clears the list once the transaction commits. No method writes an
 * event without its change.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface RegisteredEvents {
}
