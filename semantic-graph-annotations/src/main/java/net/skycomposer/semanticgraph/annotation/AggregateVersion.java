package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The version of an aggregate: the number of its saves, on a {@code long} field. Every save writes the version it
 * loaded plus one, and an aggregate with {@link AsynchronousWrites} sends it in its idempotency key
 * {@code <Aggregate>:<identity>:<version>}, so the gateway applies a resend once (ADR-35). Not JPA's {@code @Version}:
 * an asynchronous write has no row count to check it against.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface AggregateVersion {
}
