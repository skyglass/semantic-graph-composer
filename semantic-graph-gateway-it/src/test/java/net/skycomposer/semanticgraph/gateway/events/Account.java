package net.skycomposer.semanticgraph.gateway.events;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.AsynchronousWrites;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.RegisteredEvents;


/** An account of Money Trail with asynchronous writes, which registers its domain events for its next change. */
@Aggregate("Account")
@AsynchronousWrites
public class Account {
    @Identity
    String accountNumber;
    @Attribute
    BigDecimal balance;
    @AggregateVersion
    long version;
    @RegisteredEvents
    final List<Object> events = new ArrayList<>();

    Account() {
    }

    Account(final String accountNumber, final int balance) {
        this.accountNumber = accountNumber;
        this.balance = BigDecimal.valueOf(balance);
    }

    void registerEvent(final Object event) {
        this.events.add(event);
    }
}
