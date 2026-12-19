package net.skycomposer.semanticgraph.spring;

import java.sql.SQLException;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.support.JdbcTransactionManager;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * The transaction manager of an application that saves aggregates with asynchronous writes through SQL Gateway Composer
 * (ADR-36): Spring's {@link JdbcTransactionManager}, which also answers a refused commit with the library's error. The
 * gateway refuses a different transaction under an idempotency key it already holds at {@code COMMIT}
 * ({@code E-SGC-131}), where only the transaction manager sees it; this one throws {@code E-SGR-SPR-12} with what to do
 * next, and every other failure as Spring does. The Spring Boot auto-configuration provides it when the application
 * defines no transaction manager of its own.
 */
public class SemanticGraphTransactionManager extends JdbcTransactionManager {
    private static final long serialVersionUID = 1L;
    /** The task Spring names a failed commit with. */
    static final String COMMIT = "JDBC commit";
    /** The task Spring names a failed rollback with. */
    static final String ROLLBACK = "JDBC rollback";
    /**
     * The unknown outcome of this thread's failed commit: Spring rolls back after it, and on a lost connection the
     * rollback fails too and would replace it.
     */
    private static final ThreadLocal<SemanticGraphException> UNKNOWN_COMMIT = new ThreadLocal<>();

    /** @param dataSource the data source of the gateway */
    public SemanticGraphTransactionManager(final DataSource dataSource) {
        super(dataSource);
    }

    @Override
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    protected RuntimeException translateException(final String task, final SQLException exception) {
        // A synchronous save whose commit lost its connection or was cancelled may still be applied (E-SGR-SPR-16).
        if (ROLLBACK.equals(task) && UNKNOWN_COMMIT.get() != null) {
            final SemanticGraphException unknown = UNKNOWN_COMMIT.get();
            unknown.addSuppressed(exception);
            return unknown;
        }
        final Optional<SemanticGraphException> unknown = COMMIT.equals(task) ? SemanticGraphRepository
                .savedSynchronouslyIn(obtainDataSource()).flatMap(saved -> SemanticGraphRepositories.unknownOutcome(
                        exception, true, saved)) : Optional.empty();
        unknown.ifPresent(UNKNOWN_COMMIT::set);
        return SemanticGraphRepositories.differentTransactionUnderAUsedKey(exception).or(() -> unknown)
                .<RuntimeException>map(refusal -> refusal).orElseGet(() -> super.translateException(task, exception));
    }

    @Override
    protected void doCleanupAfterCompletion(final Object transaction) {
        UNKNOWN_COMMIT.remove();
        super.doCleanupAfterCompletion(transaction);
    }
}
