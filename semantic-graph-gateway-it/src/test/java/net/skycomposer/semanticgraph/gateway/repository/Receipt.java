package net.skycomposer.semanticgraph.gateway.repository;

import java.math.BigDecimal;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;

/** An append-only aggregate: inserted once, never changed or deleted (ADR-43). */
@Aggregate(value = "Receipt", appendOnly = true)
public class Receipt {
    @Identity
    String receiptId;
    @Attribute
    BigDecimal amount;

    Receipt() {
    }

    Receipt(final String receiptId, final int amount) {
        this.receiptId = receiptId;
        this.amount = BigDecimal.valueOf(amount);
    }
}
