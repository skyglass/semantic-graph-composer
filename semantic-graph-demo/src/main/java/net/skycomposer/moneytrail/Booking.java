package net.skycomposer.moneytrail;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The booking of a transfer from one account to another: the client's command, which it may send again after a lost
 * answer. Its changes are the same each time, so the gateway takes a resend once (`transfer-money`).
 *
 * @param transferId the transfer's identity
 * @param source     the paying account, as loaded
 * @param target     the receiving account, as loaded
 * @param amount     the money sent
 * @param bookedAt   the moment of the booking
 */
public record Booking(UUID transferId, Account source, Account target, BigDecimal amount, Instant bookedAt) {
    /**
     * @return what the booking saves, in one transaction and in this order: the transfer first, whose idempotency key
     *         the transaction takes, then the paying and the receiving account at the versions they were loaded at
     */
    public List<Object> changes() {
        return List.of(Transfer.between(this.transferId, this.source, this.target, this.amount, this.bookedAt),
                this.source.afterBooking(this.amount.negate()), this.target.afterBooking(this.amount));
    }
}
