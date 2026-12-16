package net.skycomposer.semanticgraph.hibernate;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.jdbc.Expectation;
import org.hibernate.mapping.Collection;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.Table;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Lets Hibernate write aggregates with asynchronous writes through SQL Gateway Composer (ADR-9): the gateway answers
 * such a write once it is durable in its write log, with no row count ({@code INSERT 0 0}), so Hibernate does not check
 * the row count of their writes, and still checks it for every other aggregate. It refuses what cannot work with
 * asynchronous writes: a version attribute, whose optimistic lock needs the row count, and a transaction that writes an
 * aggregate with asynchronous writes and one without, which the gateway refuses ({@code E-SGC-94}).
 *
 * <p>It acts only when the session factory's statement inspector is a {@link SemanticGraphStatementInspector}, which
 * {@link SemanticGraphHibernateProperties} sets; Hibernate finds it with the {@link java.util.ServiceLoader}.
 */
public final class AsynchronousWritesIntegrator implements Integrator {
    @Override
    // [impl -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    public void integrate(final Metadata metadata, final BootstrapContext bootstrapContext,
            final SessionFactoryImplementor sessionFactory) {
        if (!(sessionFactory.getSessionFactoryOptions()
                .getStatementInspector() instanceof final SemanticGraphStatementInspector inspector)) {
            return;
        }
        final Set<String> tables = inspector.asynchronousTableNames();
        final Map<String, Boolean> entities = new HashMap<>();
        for (final PersistentClass entity : metadata.getEntityBindings()) {
            final boolean asynchronous = tables.contains(name(entity.getTable()));
            entities.put(entity.getEntityName(), asynchronous);
            if (asynchronous) {
                if (entity.isVersioned()) {
                    throw new SemanticGraphException(ErrorMessage.of("E-SGR-HIB-1", "The entity " + entity
                            .getEntityName() + " has asynchronous writes and a version attribute, but the gateway"
                            + " answers an asynchronous write without a row count, which optimistic locking needs.",
                            "Remove @AsynchronousWrites from its aggregate to write it synchronously, or remove its"
                                    + " @Version attribute."));
                }
                entity.setInsertExpectation(Expectation.None::new);
                entity.setUpdateExpectation(Expectation.None::new);
                entity.setDeleteExpectation(Expectation.None::new);
            }
        }
        final Map<String, Boolean> collections = new HashMap<>();
        for (final Collection collection : metadata.getCollectionBindings()) {
            final boolean asynchronous = tables.contains(name(collection.getCollectionTable()));
            collections.put(collection.getRole(), asynchronous);
            if (asynchronous) {
                collection.setInsertExpectation(Expectation.None::new);
                collection.setUpdateExpectation(Expectation.None::new);
                collection.setDeleteExpectation(Expectation.None::new);
                collection.setDeleteAllExpectation(Expectation.None::new);
            }
        }
        final WriteModeOfTransaction writeModes = new WriteModeOfTransaction(entities, collections);
        final EventListenerRegistry listeners = sessionFactory.getServiceRegistry()
                .requireService(EventListenerRegistry.class);
        listeners.appendListeners(EventType.PRE_INSERT, writeModes);
        listeners.appendListeners(EventType.PRE_UPDATE, writeModes);
        listeners.appendListeners(EventType.PRE_DELETE, writeModes);
        listeners.appendListeners(EventType.PRE_COLLECTION_RECREATE, writeModes);
        listeners.appendListeners(EventType.PRE_COLLECTION_UPDATE, writeModes);
        listeners.appendListeners(EventType.PRE_COLLECTION_REMOVE, writeModes);
    }

    private static String name(final Table table) {
        return table == null ? "" : table.getName().toLowerCase(Locale.ROOT);
    }
}
