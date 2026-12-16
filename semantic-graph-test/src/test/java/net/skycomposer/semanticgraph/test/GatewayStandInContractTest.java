package net.skycomposer.semanticgraph.test;

import javax.sql.DataSource;

/** The gateway contract against the answering stand-in, on every build (ADR-32). */
// [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
class GatewayStandInContractTest extends GatewayContract {
    private final GatewayStandIn gateway = GatewayStandIn.answering();

    @Override
    protected DataSource gateway() {
        return this.gateway;
    }

    @Override
    protected String table() {
        return "contract";
    }
}
