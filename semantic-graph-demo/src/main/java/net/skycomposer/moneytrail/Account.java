package net.skycomposer.moneytrail;

import java.math.BigDecimal;
import java.util.LinkedHashSet;

/** An account at the bank. Its shape is generated from the domain model; its behaviour is written here. */
public class Account extends AccountBase {
    /**
     * @param accountNumber the account's number
     * @param kind          {@code personal} or {@code business}
     * @param balance       the money it holds
     * @return a new account, not saved yet
     */
    public static Account open(final String accountNumber, final String kind, final BigDecimal balance) {
        final Account account = new Account();
        account.accountNumber = accountNumber;
        account.kind = kind;
        account.balance = balance;
        account.paidTo = new LinkedHashSet<>();
        return account;
    }

    /** @return the account's number */
    public String accountNumber() {
        return this.accountNumber;
    }

    /** @return the money it holds */
    public BigDecimal balance() {
        return this.balance;
    }

    /**
     * @param target the account this one paid money to
     * @return the account after it paid the target, at the version it was loaded at; this account stays as it is
     */
    public Account paid(final Account target) {
        final Account after = afterBooking(BigDecimal.ZERO);
        after.balance = this.balance;
        after.paidTo.add(target);
        return after;
    }

    /**
     * @param amount the money a booking moves into the account, negative when it leaves
     * @return the account after the booking, at the version it was loaded at, so the same booking sent again is the
     *         same change; this account stays as it is
     */
    // Copies the owner name too, which the account still holds until a release removes it.
    @SuppressWarnings("removal")
    Account afterBooking(final BigDecimal amount) {
        final Account after = new Account();
        after.accountNumber = this.accountNumber;
        after.kind = this.kind;
        after.ownerName = this.ownerName;
        after.balance = this.balance == null ? amount : this.balance.add(amount);
        after.version = this.version;
        after.paidTo = this.paidTo == null ? new LinkedHashSet<>() : new LinkedHashSet<>(this.paidTo);
        after.beneficialOwner = this.beneficialOwner;
        return after;
    }
}
