package net.skycomposer.semanticgraph.test.gateway;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The leases of the one gateway of a test JVM: the first lease starts it, and it stays until the JVM ends, since tests
 * isolate by data, not by restarts; a run that needs a gateway of its own for each test stops it at the last release
 * ({@code semanticgraph.gateway.stop-after-last-lease}).
 *
 * @param <T> the gateway
 */
final class GatewayLease<T> {
    private final Consumer<T> stop;
    private final Consumer<T> stopAtExit;
    private final boolean stopAfterLastLease;
    private final Consumer<Runnable> atExit;
    private T current;
    private int leases;
    private boolean stopsAtExit;

    /**
     * @param stop               stops a gateway, letting it finish its work
     * @param stopAtExit         stops a gateway at once, when the JVM ends and its database may be gone already
     * @param stopAfterLastLease whether the last release stops it
     * @param atExit             registers what runs when the JVM ends
     */
    GatewayLease(final Consumer<T> stop, final Consumer<T> stopAtExit, final boolean stopAfterLastLease,
            final Consumer<Runnable> atExit) {
        this.stop = stop;
        this.stopAtExit = stopAtExit;
        this.stopAfterLastLease = stopAfterLastLease;
        this.atExit = atExit;
    }

    /**
     * @param start starts a gateway, when none runs
     * @return the running gateway
     */
    // [impl -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    synchronized T acquire(final Supplier<T> start) {
        if (this.current == null) {
            this.current = start.get();
            if (!this.stopAfterLastLease && !this.stopsAtExit) {
                this.stopsAtExit = true;
                this.atExit.accept(this::stopAtExit);
            }
        }
        this.leases++;
        return this.current;
    }

    /** Ends a lease; the last one stops the gateway only when the run asks for a gateway per lease. */
    synchronized void release() {
        if (this.leases > 0 && --this.leases == 0 && this.stopAfterLastLease) {
            stopNow();
        }
    }

    /** @return the running gateway, or {@code null} */
    synchronized T current() {
        return this.current;
    }

    private synchronized void stopAtExit() {
        if (this.current != null) {
            this.stopAtExit.accept(this.current);
            this.current = null;
        }
    }

    private synchronized void stopNow() {
        if (this.current != null) {
            this.stop.accept(this.current);
            this.current = null;
        }
    }
}
