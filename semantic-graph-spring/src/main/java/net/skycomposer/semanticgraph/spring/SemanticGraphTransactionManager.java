package net.skycomposer.semanticgraph.spring;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.jdbc.support.JdbcTransactionManager;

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

    /** @param dataSource the data source of the gateway */
    public SemanticGraphTransactionManager(final DataSource dataSource) {
        super(dataSource);
    }

    @Override
    // [impl -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    protected RuntimeException translateException(final String task, final SQLException exception) {
        return SemanticGraphRepositories.differentTransactionUnderAUsedKey(exception)
                .<RuntimeException>map(refusal -> refusal).orElseGet(() -> super.translateException(task, exception));
    }
}
