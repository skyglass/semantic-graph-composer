package net.skycomposer.moneytrail.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.SaveOutcome;

/**
 * Money Trail's HTTP endpoints. A write answers once the gateway applied it: {@code 201} or {@code 200} when it
 * did, {@code 202} while it is still pending, {@code 409} when the gateway refused it or the library refuses it, such
 * as a transfer at release 1, whose transfers have no version to key an asynchronous write with (E-SGR-SPR-14).
 * Writes take JSON only: a page of another site can send a form without asking, but the browser asks the service
 * before it sends JSON there, and the service allows no other site (no CORS configuration), so such a write never
 * arrives.
 */
@RestController
public class BankController {
    private static final Pattern REPORT = Pattern.compile("[a-z][a-z-]{0,62}");

    private final Bank bank;

    /** @param bank the bank */
    public BankController(final Bank bank) {
        this.bank = bank;
    }

    /** @return the release this instance runs */
    @GetMapping("/release")
    public Map<String, String> release() {
        return Map.of("release", this.bank.release());
    }

    /**
     * @param account the account to open: its number and the money it holds
     * @return the account and what became of its write
     */
    @PostMapping(path = "/accounts", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> open(@RequestBody final OpenAccount account) {
        if (account.accountNumber() == null || account.accountNumber().isBlank() || account.balance() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An account needs accountNumber and balance.");
        }
        final SaveOutcome outcome = this.bank.open(account.accountNumber(), account.balance());
        return answer(outcome, HttpStatus.CREATED, Map.of("accountNumber", account.accountNumber()));
    }

    /**
     * @param accountNumber the account's number
     * @return its balance
     */
    @GetMapping("/accounts/{accountNumber}")
    public Map<String, Object> account(@PathVariable final String accountNumber) {
        final BigDecimal balance = this.bank.balance(accountNumber).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "The bank has no account " + accountNumber + "."));
        return Map.of("accountNumber", accountNumber, "balance", balance);
    }

    /**
     * Books a transfer; sending it again with the same identity books it once.
     *
     * @param transferId the transfer's identity, chosen by the caller
     * @param transfer   the paying and the receiving account, and the money sent
     * @return the transfer and what became of its booking
     */
    @PutMapping(path = "/transfers/{transferId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> transfer(@PathVariable final UUID transferId,
            @RequestBody final SendTransfer transfer) {
        if (transfer.source() == null || transfer.target() == null || transfer.amount() == null
                || transfer.amount().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A transfer needs source, target, and a positive amount.");
        }
        final Optional<SaveOutcome> outcome = this.bank.transfer(transferId, transfer.source(), transfer.target(),
                transfer.amount());
        return answer(outcome.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "The bank has no account " + transfer.source() + " or " + transfer.target() + ".")), HttpStatus.OK,
                Map.of("transferId", transferId));
    }

    /**
     * @param transferId a transfer's identity
     * @return how many transfers with that identity the bank stores: 1 once booked
     */
    @GetMapping("/transfers/{transferId}")
    public Map<String, Object> stored(@PathVariable final UUID transferId) {
        return Map.of("transferId", transferId, "stored", this.bank.stored(transferId));
    }

    /**
     * @param name the report, such as {@code monthly-cash-flow}
     * @return its rows
     */
    @GetMapping("/reports/{name}")
    public List<Map<String, Object>> report(@PathVariable final String name) {
        if (!REPORT.matcher(name).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The bank has no report " + name + ".");
        }
        if (!this.bank.reportsAvailable()) {
            // Release 1's transfers have no version, and the reports read the columns release 2 adds.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The reports come with release 2; this instance runs"
                    + " release " + this.bank.release() + ". Reload once the rollout to release 2 finished.");
        }
        return this.bank.report(name);
    }

    /**
     * @param refusal the library's refusal, with its code and mitigation
     * @return the refusal as a problem of the request
     */
    @ExceptionHandler(SemanticGraphException.class)
    public ProblemDetail refused(final SemanticGraphException refusal) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, refusal.getMessage());
    }

    /**
     * @param existing the database's refusal of a second account with the same number, such as a resent open whose
     *                 first attempt was applied
     * @return the refusal as a conflict
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ProblemDetail exists(final DuplicateKeyException existing) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The bank has this account already.");
    }

    private static ResponseEntity<Map<String, Object>> answer(final SaveOutcome outcome, final HttpStatus applied,
            final Map<String, Object> what) {
        final Map<String, Object> body = new java.util.LinkedHashMap<>(what);
        body.put("outcome", outcome.state().name());
        outcome.refusal().ifPresent(refusal -> body.put("refusal", refusal.getMessage()));
        final HttpStatus status = switch (outcome.state()) {
            case APPLIED, UNCHANGED -> applied;
            case PENDING, UNKNOWN -> HttpStatus.ACCEPTED;
            case REFUSED -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(body);
    }

    /**
     * @param accountNumber the account's number
     * @param balance       the money it holds
     */
    public record OpenAccount(String accountNumber, BigDecimal balance) {
    }

    /**
     * @param source the paying account
     * @param target the receiving account
     * @param amount the money sent
     */
    public record SendTransfer(String source, String target, BigDecimal amount) {
    }
}
