package net.skycomposer.semanticgraph.hibernate.bdd;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An aggregate with asynchronous writes in the scenarios. */
@Entity
@Table(name = "shipment")
public class Shipment {
    @Id
    private String shipmentId;
    private String destination;

    protected Shipment() {
    }

    /** @param shipmentId the shipment's identity */
    public Shipment(final String shipmentId) {
        this.shipmentId = shipmentId;
        this.destination = "Berlin";
    }
}
