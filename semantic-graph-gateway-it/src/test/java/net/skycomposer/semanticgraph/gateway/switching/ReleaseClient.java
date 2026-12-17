package net.skycomposer.semanticgraph.gateway.switching;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.sql.DataSource;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;
import net.skycomposer.semanticgraph.sql.spi.AggregateStatements.Column;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;

/**
 * A client of one release: it writes with the statements its release's semantic model generates, as the library's
 * repository does (ADR-35), through the gateway's PostgreSQL protocol: a subscriber asynchronously with its
 * idempotency key, a notice synchronously.
 */
final class ReleaseClient {
    private final DataSource dataSource;
    private final AggregateStatements subscribers;
    private final AggregateStatements notices;
    private final List<String> warnings = new CopyOnWriteArrayList<>();

    /**
     * @param dataSource the gateway's PostgreSQL protocol
     * @param model      the release's semantic model
     * @param schema     the schema of the tables
     * @param leftOut    the deprecated attributes its client no longer uses
     */
    ReleaseClient(final DataSource dataSource, final SemanticModel model, final String schema,
            final Set<String> leftOut) {
        this.dataSource = dataSource;
        final PostgresqlDatabase database = new PostgresqlDatabase();
        this.subscribers = database.aggregateStatements(model, "Subscriber", Optional.of(schema), leftOut);
        this.notices = database.aggregateStatements(model, "Notice", Optional.of(schema), leftOut);
    }

    /**
     * Writes a new subscriber at version 1 in a transaction of asynchronous writes, with its idempotency key.
     *
     * @param id the subscriber's identity
     */
    void subscribe(final String id) {
        write(WriteMarker.asynchronous(Optional.of(WriteMarker.idempotencyKey("Subscriber", id, 1)))
                + this.subscribers.insert(), this.subscribers, id);
    }

    /**
     * Writes a new notice synchronously.
     *
     * @param id the notice's identity
     */
    void notice(final String id) {
        write(this.notices.insert(), this.notices, id);
    }

    /** @return the warnings the gateway answered the commits with */
    List<String> warnings() {
        return List.copyOf(this.warnings);
    }

    private void write(final String sql, final AggregateStatements statements, final String id) {
        try (Connection connection = this.dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                int index = 1;
                for (final Column column : statements.columns()) {
                    final Object value = switch (column.member()) {
                    case "subscriberId", "noticeId" -> id;
                    case "version" -> "1";
                    case "nickname" -> null;
                    default -> column.member() + " of " + id;
                    };
                    // As text: the gateway refuses binary parameters of an asynchronous write (E-PG-10).
                    if (value == null) {
                        statement.setNull(index++, Types.NULL);
                    } else {
                        statement.setObject(index++, value, Types.OTHER);
                    }
                }
                statement.executeUpdate();
            }
            connection.commit();
            for (SQLWarning warning = connection.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                this.warnings.add(String.valueOf(warning.getMessage()));
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException("The write of " + id + " failed: " + exception.getMessage(), exception);
        }
    }
}
