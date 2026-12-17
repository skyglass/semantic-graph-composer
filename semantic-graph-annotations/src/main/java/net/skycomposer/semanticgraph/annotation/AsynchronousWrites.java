package net.skycomposer.semanticgraph.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Writes the aggregate asynchronously through SQL Gateway Composer: each write is marked with the gateway's leading
 * {@code /* sgc: async *}{@code /} comment, so the gateway answers it once it is durable in its write log and applies the
 * buffered writes in batches (ADR-9). Only an {@link Aggregate} can be written asynchronously, and it needs an
 * {@link AggregateVersion}, which gives its writes their idempotency key (ADR-35).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface AsynchronousWrites {
}
