package net.skycomposer.semanticgraph.hibernate.bdd;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An aggregate with synchronous writes in the scenarios. */
@Entity
@Table(name = "customer")
public class Customer {
    @Id
    private String customerId;
    private String fullName;

    protected Customer() {
    }

    /** @param customerId the customer's identity */
    public Customer(final String customerId) {
        this.customerId = customerId;
        this.fullName = "Ada Lovelace";
    }
}
