package net.skycomposer.moneytrail.service;

import java.io.EOFException;
import java.math.BigDecimal;
import java.net.SocketException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import net.skycomposer.moneytrail.Account;
import net.skycomposer.moneytrail.Booking;
import net.skycomposer.moneytrail.Transfer;
import net.skycomposer.semanticgraph.spring.SaveOutcome;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.spi.WriteMarker;

/**
 * What Money Trail's service does for its callers: accounts opened and transfers booked through the gateway as
 * asynchronous writes, each answered once the gateway applied it, and balances and reports read through the gateway.
 */
public class Bank {
    /** How long a caller waits for the gateway to apply a write before the answer says it is still pending. */
    static final Duration APPLY_WAIT = Duration.ofSeconds(30);

    /** The parameters of every report: months in UTC, and the name of an account without a beneficial owner. */
    private static final Map<String, Object> REPORT_PARAMETERS = Map.of("zone", "UTC", "noOwner", "no owner");

    private final MoneyTrailRelease release;
    private final SemanticGraphRepositories repositories;
    private final TransactionTemplate transaction;
    private final SemanticGraphTemplate template;
    private final JdbcTemplate rows;
    private final Optional<String> schema;

    /**
     * @param release      the release this instance runs
     * @param repositories the repositories of the release's model
     * @param transaction  the transactions of the repositories' data source
     * @param template     the semantic queries and reports of the release's model
     * @param rows         plain reads through the same data source
     * @param schema       the schema of the tables; the search path when empty
     */
    public Bank(final MoneyTrailRelease release, final SemanticGraphRepositories repositories,
            final TransactionTemplate transaction, final SemanticGraphTemplate template, final JdbcTemplate rows,
            final Optional<String> schema) {
        this.release = release;
        this.repositories = repositories;
        this.transaction = transaction;
        this.template = template;
        this.rows = rows;
        this.schema = schema;
    }

    /** @return the release this instance runs */
    public String release() {
        return this.release.release();
    }

    /** @return whether this release answers the reports, which read the columns release 2 adds */
    public boolean reportsAvailable() {
        return Integer.parseInt(this.release.release()) >= 2;
    }

    /**
     * Opens a personal account with money on it and waits until the gateway applied it.
     *
     * @param accountNumber the account's number
     * @param balance       the money it holds
     * @return what became of the write
     */
    public SaveOutcome open(final String accountNumber, final BigDecimal balance) {
        return onceMoreAfterABrokenConnection(() -> openOnce(accountNumber, balance));
    }

    private SaveOutcome openOnce(final String accountNumber, final BigDecimal balance) {
        final Account account = Account.open(accountNumber, "personal", balance);
        this.transaction.executeWithoutResult(status -> accounts().save(account));
        // Release 1 writes accounts synchronously: the commit applied it. Release 2 writes them asynchronously, and a
        // new account's transaction is keyed at version 1.
        return asynchronous("Account")
                ? this.repositories.awaitOutcome(WriteMarker.idempotencyKey("Account", accountNumber, 1), APPLY_WAIT)
                : SaveOutcome.APPLIED;
    }

    /**
     * Books a transfer: the transfer and both accounts in one transaction, sent again with the same identity after a
     * lost answer, which the gateway takes once.
     *
     * @param transferId the transfer's identity, chosen by the caller
     * @param source     the paying account
     * @param target     the receiving account
     * @param amount     the money sent
     * @return what became of the booking; empty when an account is not found
     */
    public Optional<SaveOutcome> transfer(final UUID transferId, final String source, final String target,
            final BigDecimal amount) {
        // A resend has the same identity, so the gateway takes the transfer once.
        return onceMoreAfterABrokenConnection(() -> transferOnce(transferId, source, target, amount));
    }

    private Optional<SaveOutcome> transferOnce(final UUID transferId, final String source, final String target,
            final BigDecimal amount) {
        // A resend after a lost answer finds the transfer booked: booking it again would read the accounts at their
        // new versions, a different transaction under the same key, which the gateway refuses (E-SGC-131).
        if (stored(transferId) > 0) {
            return Optional.of(SaveOutcome.APPLIED);
        }
        final Optional<Account> paying = accounts().findById(source);
        final Optional<Account> receiving = accounts().findById(target);
        if (paying.isEmpty() || receiving.isEmpty()) {
            return Optional.empty();
        }
        final Booking booking = new Booking(transferId, paying.get(), receiving.get(), amount, Instant.now());
        this.transaction.executeWithoutResult(status -> {
            for (final Object change : booking.changes()) {
                if (change instanceof final Transfer transfer) {
                    this.repositories.repository(Transfer.class).save(transfer);
                } else {
                    accounts().save((Account) change);
                }
            }
        });
        // The transfer is the booking's first save, so its key is the transaction's (ADR-35).
        return Optional.of(this.repositories.awaitOutcome(WriteMarker.idempotencyKey("Transfer", transferId, 1),
                APPLY_WAIT));
    }

    /**
     * @param transferId a transfer's identity
     * @return how many transfers with that identity are stored: 1 once booked, never more
     */
    public int stored(final UUID transferId) {
        final Integer count = this.rows.queryForObject("SELECT count(*) FROM " + table("transfer")
                + " WHERE transfer_id = ?", Integer.class, transferId);
        return count == null ? 0 : count;
    }

    /**
     * @param accountNumber an account's number
     * @return the money it holds; empty when the bank does not find it
     */
    public Optional<BigDecimal> balance(final String accountNumber) {
        return accounts().findById(accountNumber).map(Account::balance);
    }

    /**
     * @param name the native query of a report, such as {@code monthly-cash-flow}
     * @return its rows, read through the gateway
     */
    public List<Map<String, Object>> report(final String name) {
        return this.template.nativeQuery(name, REPORT_PARAMETERS);
    }

    /**
     * Runs a write, and once more when the connection to a gateway instance broke under it, such as when the instance
     * stopped: the pool then connects to another instance. A resent write is the same write: the same transfer, which
     * the gateway takes once, or the same account, which a second open refuses as existing.
     */
    static <T> T onceMoreAfterABrokenConnection(final Supplier<T> write) {
        try {
            return write.get();
        } catch (final RuntimeException exception) {
            if (!brokenConnection(exception)) {
                throw exception;
            }
            return write.get();
        }
    }

    /**
     * @param failure a failure of a write
     * @return whether a connection broke under it: an SQL state of class 08 (connection exception), or the pool or the
     *         socket lost the connection
     */
    static boolean brokenConnection(final Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof final SQLException sql && sql.getSQLState() != null
                    && sql.getSQLState().startsWith("08")) {
                return true;
            }
            if (cause instanceof CannotGetJdbcConnectionException || cause instanceof SocketException
                    || cause instanceof EOFException) {
                return true;
            }
            if (cause.getCause() == cause) {
                break;
            }
        }
        return false;
    }

    private boolean asynchronous(final String concept) {
        return this.release.model().concept(concept).map(found -> found.asynchronousWrites()).orElse(false);
    }

    private SemanticGraphRepository<Account, String> accounts() {
        return this.repositories.repository(Account.class);
    }

    private String table(final String name) {
        return this.schema.map(value -> value + "." + name).orElse(name);
    }
}
