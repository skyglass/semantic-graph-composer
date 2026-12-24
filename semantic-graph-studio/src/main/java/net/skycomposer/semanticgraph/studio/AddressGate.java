package net.skycomposer.semanticgraph.studio;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

/**
 * The gate of the workspaces' addresses (refuse-other-accounts-at-a-workspaces-address): a ticket the studio gives a
 * person it admitted to a workspace, claimed once at that workspace's address, and the gate's session it then opens
 * there, for that address only. Both live in the studio's memory: a restart of the studio asks everybody to log in
 * again at the address.
 */
public final class AddressGate {
    /** How long a ticket can be claimed. */
    static final Duration TICKET = Duration.ofSeconds(60);
    /** How long the gate's session at an address lasts. */
    static final Duration SESSION = Duration.ofHours(8);
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Admission> tickets = new ConcurrentHashMap<>();
    private final Map<String, Admission> sessions = new ConcurrentHashMap<>();
    private final Clock clock;

    /** @param clock the clock of the tickets' and sessions' expiry */
    public AddressGate(final Clock clock) {
        this.clock = clock;
    }

    /**
     * @param subject   the person the studio admitted
     * @param workspace the workspace whose address admits them
     * @return the ticket, claimed once within {@link #TICKET} at that address
     */
    public String ticket(final String subject, final WorkspaceName workspace) {
        final String ticket = secret();
        this.tickets.put(ticket, new Admission(subject, workspace.slug(), this.clock.instant().plus(TICKET)));
        return ticket;
    }

    /**
     * @param ticket the ticket
     * @param slug   the workspace whose address claims it
     * @return the gate's new session at that address, if the ticket is valid there; it is used up either way
     */
    public Optional<String> claim(final String ticket, final String slug) {
        final Admission admission = ticket == null ? null : this.tickets.remove(ticket);
        if (admission == null || !admission.slug().equals(slug) || expired(admission)) {
            return Optional.empty();
        }
        final String session = secret();
        this.sessions.put(session, new Admission(admission.subject(), slug, this.clock.instant().plus(SESSION)));
        return Optional.of(session);
    }

    /**
     * @param session the gate's session from the address's cookie, or {@code null}
     * @return the session's admission, if it is valid
     */
    public Optional<Admission> admission(final String session) {
        final Admission admission = session == null ? null : this.sessions.get(session);
        if (admission == null) {
            return Optional.empty();
        }
        if (expired(admission)) {
            this.sessions.remove(session);
            return Optional.empty();
        }
        return Optional.of(admission);
    }

    private boolean expired(final Admission admission) {
        return !this.clock.instant().isBefore(admission.until());
    }

    private String secret() {
        final byte[] bytes = new byte[32];
        this.random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * @param subject the admitted person's Keycloak subject
     * @param slug    the workspace whose address admits them
     * @param until   when the admission ends
     */
    public record Admission(String subject, String slug, Instant until) {
    }
}
