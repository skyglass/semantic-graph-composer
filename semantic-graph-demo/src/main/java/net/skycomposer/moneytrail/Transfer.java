package net.skycomposer.moneytrail;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AsynchronousWrites;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Concept;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.Relation;
import net.skycomposer.semanticgraph.annotation.Rule;

/** Money sent from one account to another; written asynchronously through the gateway. */
@Aggregate
@AsynchronousWrites
@Concept(definition = "An amount of money sent from one account to another at a moment.")
@Rule(id = "dom~money-trail.transfer-ring~1", statement = "Transfers that come back to the account they started from "
        + "within 30 days form a ring, and every account of the ring is flagged.")
public class Transfer {
    @Identity
    UUID transferId;

    @Relation(cardinality = Cardinality.ONE)
    Account source;

    @Relation(cardinality = Cardinality.ONE)
    Account target;

    @Attribute(required = true)
    BigDecimal amount;

    @Attribute(required = true)
    Instant bookedAt;
}
