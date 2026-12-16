package net.skycomposer.semanticgraph.hibernate.bdd;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** An aggregate with asynchronous writes and a version attribute, which Hibernate must refuse. */
@Entity
@Table(name = "versioned_shipment")
public class VersionedShipment {
    @Id
    private String shipmentId;
    @Version
    private long version;

    protected VersionedShipment() {
    }
}
