package net.skycomposer.semanticgraph.gateway.repository;

import java.util.LinkedHashSet;
import java.util.Set;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.Relation;

/** An aggregate with synchronous writes and a relationship to many, saved by the library's own repository. */
@Aggregate("Customer")
public class Customer {
    @Identity
    String customerId;
    @Attribute
    String fullName;
    @AggregateVersion
    long version;
    @Relation(cardinality = Cardinality.MANY)
    Set<Customer> knows = new LinkedHashSet<>();

    Customer() {
    }

    Customer(final String customerId, final String fullName) {
        this.customerId = customerId;
        this.fullName = fullName;
    }
}
