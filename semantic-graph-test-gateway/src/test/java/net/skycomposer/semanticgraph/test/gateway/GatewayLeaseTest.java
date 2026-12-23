package net.skycomposer.semanticgraph.test.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/** The gateway of a test JVM starts once and stays until the JVM ends, unless a run asks for a gateway per lease. */
// [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
class GatewayLeaseTest {
    private final AtomicInteger starts = new AtomicInteger();
    private final List<String> stopped = new ArrayList<>();
    private final List<String> stoppedAtExit = new ArrayList<>();
    private final List<Runnable> atExit = new ArrayList<>();

    @Test
    void reusesTheRunningGatewayAfterTheLastReleaseAndStopsItAtOnceWhenTheJvmEnds() {
        final GatewayLease<String> lease = new GatewayLease<>(this.stopped::add, this.stoppedAtExit::add, false,
                this.atExit::add);

        final String first = lease.acquire(this::start);
        lease.release();
        final String second = lease.acquire(this::start);
        lease.release();

        assertThat(second).isEqualTo(first);
        assertThat(this.starts).hasValue(1);
        assertThat(this.stopped).isEmpty();
        assertThat(this.atExit).hasSize(1);
        this.atExit.getFirst().run();
        assertThat(this.stoppedAtExit).containsExactly(first);
        assertThat(this.stopped).isEmpty();
    }

    @Test
    void stopsTheGatewayAtTheLastReleaseWhenARunAsksForAGatewayPerLease() {
        final GatewayLease<String> lease = new GatewayLease<>(this.stopped::add, this.stoppedAtExit::add, true,
                this.atExit::add);

        final String first = lease.acquire(this::start);
        final String shared = lease.acquire(this::start);
        lease.release();
        assertThat(this.stopped).isEmpty();
        lease.release();
        final String second = lease.acquire(this::start);

        assertThat(shared).isEqualTo(first);
        assertThat(this.stopped).containsExactly(first);
        assertThat(second).isNotEqualTo(first);
        assertThat(this.atExit).isEmpty();
    }

    private String start() {
        return "gateway-" + this.starts.incrementAndGet();
    }
}
