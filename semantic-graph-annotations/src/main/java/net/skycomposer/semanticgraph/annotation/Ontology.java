package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the ontology of the concepts in a package: the namespace IRI of its terms and the prefix of their short form.
 * Without it, the namespace is derived from the package ({@code urn:semantic-graph:<package>#}).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PACKAGE)
public @interface Ontology {
    /** @return the namespace IRI of the ontology's terms, ending with {@code #} or {@code /} */
    String namespace();

    /** @return the prefix of the namespace in the ontology's Turtle form; the last package segment when empty */
    String prefix() default "";
}
