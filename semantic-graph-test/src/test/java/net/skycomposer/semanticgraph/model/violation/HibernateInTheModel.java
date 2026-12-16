package net.skycomposer.semanticgraph.model.violation;

import org.hibernate.Session;

/** A core class that breaks ADR-17, only to show that the architecture rule fails it. */
public final class HibernateInTheModel {
    private HibernateInTheModel() {
    }

    /** @return the class of Hibernate's session, which the core must never name */
    public static Class<?> session() {
        return Session.class;
    }
}
