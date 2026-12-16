package net.skycomposer.semanticgraph.hibernate.bdd;

import java.util.Map;
import java.util.function.Supplier;

import net.skycomposer.semanticgraph.test.GatewayStandIn;

/**
 * The level the scenarios of {@code gateway-persistence-configurer} run at (ADR-32): against the answering stand-in of
 * the gateway on every build, or, for the scenarios tagged {@code @gateway}, against a real gateway that a hook of the
 * integration tests installs.
 */
public final class GatewayLevel {
    private static volatile Supplier<GatewayStandIn> gateways = GatewayStandIn::answering;
    private static volatile Map<String, Object> settings = Map.of();

    private GatewayLevel() {
    }

    /**
     * Runs the scenarios from now on against a real gateway.
     *
     * @param gateway  a stand-in that forwards to the real gateway, new for each scenario
     * @param settings the Hibernate settings the real gateway needs, such as the schema
     */
    public static void atTheRealGateway(final Supplier<GatewayStandIn> gateway, final Map<String, Object> settings) {
        GatewayLevel.gateways = gateway;
        GatewayLevel.settings = Map.copyOf(settings);
    }

    static GatewayStandIn gateway() {
        return gateways.get();
    }

    static Map<String, Object> settings() {
        return settings;
    }
}
