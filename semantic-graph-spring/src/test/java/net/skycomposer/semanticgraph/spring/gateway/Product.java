package net.skycomposer.semanticgraph.spring.gateway;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The aggregate with asynchronous writes, mapped by Hibernate to its generated table. */
@Entity
@Table(name = "product", schema = GatewayEnvironment.SCHEMA)
public class Product {
    @Id
    @Column(name = "product_id")
    private String productId;
    @Column(name = "title")
    private String title;

    protected Product() {
    }

    /** @param productId the product's identity */
    public Product(final String productId) {
        this.productId = productId;
        this.title = "Ontology Engineering";
    }
}
