package net.skycomposer.semanticgraph.gateway.events;

import java.util.List;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.SemanticModel;


/** The semantic model of {@link Account}, {@link Transfer}, and their events, as the annotation processor compiles it. */
final class EventModels {
    private EventModels() {
    }

    static SemanticModel moneyTrail() {
        final Concept account = new Concept("Account", Account.class.getName(), ConceptKind.AGGREGATE, "", "",
                List.of(), new Attribute("accountNumber", Datatype.TEXT, true), List.of(new Attribute("balance",
                        Datatype.DECIMAL, false), new Attribute("version", Datatype.BIGINT, true)), List.of(),
                List.of(), true, "version");
        final Concept transfer = new Concept("Transfer", Transfer.class.getName(), ConceptKind.AGGREGATE, "", "",
                List.of(), new Attribute("transferId", Datatype.TEXT, true), List.of(new Attribute("source",
                        Datatype.TEXT, false), new Attribute("target", Datatype.TEXT, false), new Attribute("amount",
                                Datatype.DECIMAL, false), new Attribute("bookedAt", Datatype.TIMESTAMP, false),
                        new Attribute("version", Datatype.BIGINT, true)), List.of(), List.of(), true, "version");
        final EventType transferred = new EventType("MoneyTransferred", MoneyTransferred.class.getName(), "Transfer",
                1, List.of(new Attribute("transferId", Datatype.TEXT, false), new Attribute("source", Datatype.TEXT,
                        false), new Attribute("target", Datatype.TEXT, false), new Attribute("amount",
                                Datatype.DECIMAL, false), new Attribute("bookedAt", Datatype.TIMESTAMP, false)));
        final EventType closed = new EventType("AccountClosed", AccountClosed.class.getName(), "Account", 1,
                List.of(new Attribute("accountNumber", Datatype.TEXT, false), new Attribute("closedAt",
                        Datatype.TIMESTAMP, false)));
        return new SemanticModel("urn:mt#", "mt", List.of(account, transfer), List.of(transferred, closed));
    }
}
