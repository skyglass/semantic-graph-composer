package net.skycomposer.moneytrail;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import net.skycomposer.semanticgraph.annotation.DomainEvent;

/**
 * The fact that a transfer was booked.
 *
 * @param transferId the transfer
 * @param source     the account the money left
 * @param target     the account the money reached
 * @param amount     the amount
 * @param bookedAt   when it was booked
 */
@DomainEvent(aggregate = Transfer.class)
public record MoneyTransferred(UUID transferId, String source, String target, BigDecimal amount, Instant bookedAt) {
}
