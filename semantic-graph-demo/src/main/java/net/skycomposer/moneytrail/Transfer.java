package net.skycomposer.moneytrail;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A transfer between two accounts. Its shape is generated from the domain model; its behaviour is written here. */
public class Transfer extends TransferBase {
    /**
     * @param transferId the transfer's identity, chosen by the client, so a resend is the same transfer
     * @param source     the paying account
     * @param target     the receiving account
     * @param amount     the money sent
     * @param bookedAt   the moment of the booking
     * @return the new transfer, not saved yet
     */
    static Transfer between(final UUID transferId, final Account source, final Account target,
            final BigDecimal amount, final Instant bookedAt) {
        final Transfer transfer = new Transfer();
        transfer.transferId = transferId;
        transfer.source = source;
        transfer.target = target;
        transfer.amount = amount;
        transfer.bookedAt = bookedAt;
        // The fact "money transferred" is recorded with the transfer, in the same transaction (see-who-booked-a-transfer).
        transfer.registerEvent(new MoneyTransferred(transferId, source.accountNumber(), target.accountNumber(), amount,
                bookedAt));
        return transfer;
    }
}
