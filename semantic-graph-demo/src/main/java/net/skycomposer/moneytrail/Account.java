package net.skycomposer.moneytrail;

import java.math.BigDecimal;
import java.util.Set;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Concept;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.Relation;

/** An account at the bank, identified by its account number. */
@Aggregate
@Concept(definition = "An account at the bank that holds money and sends and receives transfers.")
public class Account {
    @Identity
    String accountNumber;

    /** {@code personal} or {@code business}. */
    @Attribute(required = true)
    String kind;

    /** The owner's name as written on the account; replaced by the beneficial owner in version 2. */
    @Attribute
    String ownerName;

    @Attribute
    BigDecimal balance;

    /** The accounts this account sent money to directly. */
    @Relation
    Set<Account> paidTo;
}
