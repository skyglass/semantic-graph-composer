package net.skycomposer.semanticgraph.gateway.events;

import java.time.Instant;

import net.skycomposer.semanticgraph.annotation.DomainEvent;
import net.skycomposer.semanticgraph.annotation.RecordedAt;


/** The closing event of an account: the fact that it was closed, recorded at the version its deletion advances to. */
@DomainEvent(aggregate = Account.class)
public record AccountClosed(String accountNumber, @RecordedAt Instant closedAt) {
}
