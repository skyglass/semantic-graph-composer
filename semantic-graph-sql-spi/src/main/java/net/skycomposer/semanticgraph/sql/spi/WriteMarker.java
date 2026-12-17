package net.skycomposer.semanticgraph.sql.spi;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * SQL Gateway Composer's leading {@code sgc:} comment, which makes a transaction's writes asynchronous and may carry its
 * idempotency key (ADR-9, ADR-35). Without the gateway it is a comment.
 */
public final class WriteMarker {
    /** The marker of an asynchronous write without a key. */
    public static final String ASYNCHRONOUS = "/* sgc: async */ ";

    private WriteMarker() {
    }

    /**
     * @param concept  the aggregate's concept, such as {@code Payment}
     * @param identity its identity
     * @param version  the version the save writes
     * @return the key {@code <concept>:<identity>:<version>}, the identity percent-encoded, so it holds no space and no
     *         quote, which the gateway's marker refuses
     */
    // [impl -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    public static String idempotencyKey(final String concept, final Object identity, final long version) {
        return concept + ":" + URLEncoder.encode(String.valueOf(identity), StandardCharsets.UTF_8) + ":" + version;
    }

    /**
     * @param key the idempotency key of the transaction; empty for none
     * @return the leading comment of an asynchronous write, with the key when there is one
     */
    // [impl -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    public static String asynchronous(final Optional<String> key) {
        return key.map(value -> "/* sgc: async key='" + value + "' */ ").orElse(ASYNCHRONOUS);
    }
}
