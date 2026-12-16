package net.skycomposer.semanticgraph.hibernate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.event.spi.PreCollectionRecreateEvent;
import org.hibernate.event.spi.PreCollectionRecreateEventListener;
import org.hibernate.event.spi.PreCollectionRemoveEvent;
import org.hibernate.event.spi.PreCollectionRemoveEventListener;
import org.hibernate.event.spi.PreCollectionUpdateEvent;
import org.hibernate.event.spi.PreCollectionUpdateEventListener;
import org.hibernate.event.spi.PreDeleteEvent;
import org.hibernate.event.spi.PreDeleteEventListener;
import org.hibernate.event.spi.PreInsertEvent;
import org.hibernate.event.spi.PreInsertEventListener;
import org.hibernate.event.spi.PreUpdateEvent;
import org.hibernate.event.spi.PreUpdateEventListener;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Keeps each transaction to one write mode, as SQL Gateway Composer does: the first write of a transaction chooses it,
 * and the gateway refuses a later write of the other mode ({@code E-SGC-94}). This listener refuses it before
 * Hibernate sends the statement, naming both entities; the asynchronous writes before it are held by the gateway until
 * the commit, so nothing of the rolled back transaction reaches the database.
 */
final class WriteModeOfTransaction implements PreInsertEventListener, PreUpdateEventListener, PreDeleteEventListener,
        PreCollectionRecreateEventListener, PreCollectionUpdateEventListener, PreCollectionRemoveEventListener {
    private static final long serialVersionUID = 1L;

    private final Map<String, Boolean> entities;
    private final Map<String, Boolean> collections;
    private final transient Map<SharedSessionContractImplementor, FirstWrite> firstWrites = Collections
            .synchronizedMap(new WeakHashMap<>());

    /**
     * @param entities    whether each entity has asynchronous writes, by entity name
     * @param collections whether each collection has asynchronous writes, by role
     */
    WriteModeOfTransaction(final Map<String, Boolean> entities, final Map<String, Boolean> collections) {
        this.entities = Map.copyOf(entities);
        this.collections = Map.copyOf(collections);
    }

    @Override
    public boolean onPreInsert(final PreInsertEvent event) {
        entity(event.getSession(), event.getPersister().getEntityName());
        return false;
    }

    @Override
    public boolean onPreUpdate(final PreUpdateEvent event) {
        entity(event.getSession(), event.getPersister().getEntityName());
        return false;
    }

    @Override
    public boolean onPreDelete(final PreDeleteEvent event) {
        entity(event.getSession(), event.getPersister().getEntityName());
        return false;
    }

    @Override
    public void onPreRecreateCollection(final PreCollectionRecreateEvent event) {
        collection(event.getSession(), event.getCollection().getRole());
    }

    @Override
    public void onPreUpdateCollection(final PreCollectionUpdateEvent event) {
        collection(event.getSession(), event.getCollection().getRole());
    }

    @Override
    public void onPreRemoveCollection(final PreCollectionRemoveEvent event) {
        collection(event.getSession(), event.getCollection().getRole());
    }

    private void entity(final SharedSessionContractImplementor session, final String entity) {
        written(session, entity, this.entities.getOrDefault(entity, false));
    }

    private void collection(final SharedSessionContractImplementor session, final String role) {
        written(session, role, this.collections.getOrDefault(role, false));
    }

    // [impl -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    void written(final SharedSessionContractImplementor session, final String written, final boolean asynchronous) {
        if (!session.isTransactionInProgress()) {
            return;
        }
        final FirstWrite first = this.firstWrites.get(session);
        if (first == null) {
            this.firstWrites.put(session, new FirstWrite(written, asynchronous));
            session.getTransactionCompletionCallbacks()
                    .registerCallback((success, completed) -> this.firstWrites.remove(completed));
            return;
        }
        if (first.asynchronous() != asynchronous) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-HIB-2", "The transaction writes " + first.written()
                    + (first.asynchronous() ? " with asynchronous writes" : " with synchronous writes") + " and then "
                    + written + (asynchronous ? " with asynchronous writes" : " with synchronous writes")
                    + ", but SQL Gateway Composer writes a transaction in one mode only.",
                    "Write them in separate transactions, and roll this one back."));
        }
    }

    /**
     * @param written      the entity or collection the transaction wrote first
     * @param asynchronous whether it has asynchronous writes
     */
    private record FirstWrite(String written, boolean asynchronous) {
    }
}
