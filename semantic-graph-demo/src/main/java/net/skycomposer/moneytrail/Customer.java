package net.skycomposer.moneytrail;

/** A customer of the bank. Its shape is generated from the domain model; its behaviour is written here. */
public class Customer extends CustomerBase {
    /**
     * @param fullName the customer's full name, also their identity in the demo
     * @return a new customer without accounts, not saved yet
     */
    public static Customer named(final String fullName) {
        final Customer customer = new Customer();
        customer.customerId = fullName;
        customer.fullName = fullName;
        customer.owns = new java.util.LinkedHashSet<>();
        customer.coOwnerOf = new java.util.LinkedHashSet<>();
        return customer;
    }

    /**
     * @param accountNumber the new account's number
     * @param kind          {@code personal} or {@code business}
     * @return the new account, owned by this customer, not saved yet
     */
    public Account opens(final String accountNumber, final String kind) {
        final Account account = Account.open(accountNumber, kind, java.math.BigDecimal.ZERO);
        this.owns.add(account);
        return account;
    }

    /**
     * @param accountNumber the new account's number
     * @param kind          {@code personal} or {@code business}
     * @return the new account, owned by this customer, who is also its beneficial owner, not saved yet
     */
    public Account holds(final String accountNumber, final String kind) {
        final Account account = opens(accountNumber, kind);
        account.beneficialOwner = this;
        return account;
    }
}
