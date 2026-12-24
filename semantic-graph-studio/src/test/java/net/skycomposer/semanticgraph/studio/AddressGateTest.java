package net.skycomposer.semanticgraph.studio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

class AddressGateTest {
    private Instant now = Instant.parse("2026-12-24T10:00:00Z");
    private final AddressGate gate = new AddressGate(new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return AddressGateTest.this.now;
        }
    });

    @Test
    void claimsATicketOnceAtItsOwnAddress() {
        final String ticket = this.gate.ticket("ada-subject", new WorkspaceName("ada"));
        final String session = this.gate.claim(ticket, "ada").orElseThrow();
        assertThat(this.gate.admission(session)).hasValueSatisfying(admission -> {
            assertThat(admission.subject()).isEqualTo("ada-subject");
            assertThat(admission.slug()).isEqualTo("ada");
        });
        assertThat(this.gate.claim(ticket, "ada")).isEmpty();
    }

    @Test
    void refusesATicketAtAnotherAddressAndUsesItUp() {
        final String ticket = this.gate.ticket("ada-subject", new WorkspaceName("ada"));
        assertThat(this.gate.claim(ticket, "bo")).isEmpty();
        assertThat(this.gate.claim(ticket, "ada")).isEmpty();
    }

    @Test
    void refusesAnExpiredTicketAndAnUnknownOne() {
        final String ticket = this.gate.ticket("ada-subject", new WorkspaceName("ada"));
        this.now = this.now.plus(AddressGate.TICKET);
        assertThat(this.gate.claim(ticket, "ada")).isEmpty();
        assertThat(this.gate.claim("not-a-ticket", "ada")).isEmpty();
        assertThat(this.gate.claim(null, "ada")).isEmpty();
    }

    @Test
    void endsASessionAtItsExpiry() {
        final String session = this.gate.claim(this.gate.ticket("ada-subject", new WorkspaceName("ada")), "ada")
                .orElseThrow();
        this.now = this.now.plus(AddressGate.SESSION).minus(Duration.ofSeconds(1));
        assertThat(this.gate.admission(session)).isPresent();
        this.now = this.now.plus(Duration.ofSeconds(1));
        assertThat(this.gate.admission(session)).isEmpty();
        assertThat(this.gate.admission(null)).isEmpty();
        assertThat(this.gate.admission("unknown")).isEmpty();
    }
}
