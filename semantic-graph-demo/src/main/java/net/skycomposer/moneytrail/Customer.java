package net.skycomposer.moneytrail;

import java.util.Set;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Concept;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.Relation;

/** A person or company that owns accounts at the bank; also called a client. */
@Aggregate
@Concept(definition = "A person or company that owns accounts at the bank.")
public class Customer {
    @Identity
    String customerId;

    @Attribute(required = true)
    String fullName;

    /** The accounts the customer owns. */
    @Relation
    Set<Account> owns;

    /** The customers who own an account together with this one; it holds in both directions. */
    @Relation(symmetric = true)
    Set<Customer> coOwnerOf;
}
