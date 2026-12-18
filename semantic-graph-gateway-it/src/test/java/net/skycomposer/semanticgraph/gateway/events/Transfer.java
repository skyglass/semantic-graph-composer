package net.skycomposer.semanticgraph.gateway.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.AsynchronousWrites;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.RegisteredEvents;


/** A transfer of Money Trail with asynchronous writes, which registers its domain events for its next change. */
@Aggregate("Transfer")
@AsynchronousWrites
public class Transfer {
    @Identity
    String transferId;
    @Attribute
    String source;
    @Attribute
    String target;
    @Attribute
    BigDecimal amount;
    @Attribute
    Instant bookedAt;
    @AggregateVersion
    long version;
    @RegisteredEvents
    final List<Object> events = new ArrayList<>();

    Transfer() {
    }

    Transfer(final String transferId, final String source, final String target, final int amount,
            final Instant bookedAt) {
        this.transferId = transferId;
        this.source = source;
        this.target = target;
        this.amount = BigDecimal.valueOf(amount);
        this.bookedAt = bookedAt;
    }

    void registerEvent(final Object event) {
        this.events.add(event);
    }
}
