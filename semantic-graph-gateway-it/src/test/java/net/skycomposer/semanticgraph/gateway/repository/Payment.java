package net.skycomposer.semanticgraph.gateway.repository;

import java.math.BigDecimal;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.AsynchronousWrites;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;

/** An aggregate with asynchronous writes, saved by the library's own repository. */
@Aggregate("Payment")
@AsynchronousWrites
public class Payment {
    @Identity
    String paymentId;
    @Attribute
    BigDecimal amount;
    @AggregateVersion
    long version;

    Payment() {
    }

    Payment(final String paymentId, final int amount) {
        this.paymentId = paymentId;
        this.amount = BigDecimal.valueOf(amount);
    }
}
