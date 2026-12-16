package net.skycomposer.semanticgraph.gateway;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An aggregate with synchronous writes, mapped by Hibernate to its generated table, in
 * the schema of the test (Hibernate's default schema). */
@Entity
@Table(name = "customer")
public class Customer {
    @Id
    @Column(name = "customer_id")
    private String customerId;
    @Column(name = "full_name")
    private String fullName;

    protected Customer() {
    }

    /** @param customerId the customer's identity */
    public Customer(final String customerId) {
        this.customerId = customerId;
        this.fullName = "Ada Lovelace";
    }
}
