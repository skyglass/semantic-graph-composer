package net.skycomposer.semanticgraph.gateway.events;

import java.math.BigDecimal;
import java.time.Instant;

import net.skycomposer.semanticgraph.annotation.DomainEvent;
import net.skycomposer.semanticgraph.annotation.RecordedAt;


/** The fact that a transfer was booked, recorded at the time of its booking. */
@DomainEvent(aggregate = Transfer.class)
public record MoneyTransferred(String transferId, String source, String target, BigDecimal amount,
        @RecordedAt Instant bookedAt) {
}
