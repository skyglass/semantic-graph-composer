package net.skycomposer.semanticgraph.spring.gateway;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An aggregate with synchronous writes, mapped by Hibernate to its generated table. */
@Entity
@Table(name = "customer", schema = GatewayEnvironment.SCHEMA)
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
