package net.skycomposer.semanticgraph.gateway.repository;

import java.math.BigDecimal;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.AsynchronousWrites;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;

/** An aggregate with asynchronous writes that payments take money from, saved by the library's own repository. */
@Aggregate("Wallet")
@AsynchronousWrites
public class Wallet {
    @Identity
    String walletId;
    @Attribute
    BigDecimal balance;
    @AggregateVersion
    long version;

    Wallet() {
    }

    Wallet(final String walletId, final int balance) {
        this.walletId = walletId;
        this.balance = BigDecimal.valueOf(balance);
    }
}
