package net.skycomposer.semanticgraph.gateway.workspaces;

import java.util.Set;

import javax.sql.DataSource;

import org.testcontainers.containers.Network;

import io.cucumber.java.AfterAll;
import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.api.model.NamespaceBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.test.gateway.TokenLogins;
import net.skycomposer.semanticgraph.workspaces.Cluster;
import net.skycomposer.semanticgraph.workspaces.DatabaseAdministrator;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.KeycloakIdentityProvider;
import net.skycomposer.semanticgraph.workspaces.KubernetesCluster;
import net.skycomposer.semanticgraph.workspaces.PostgresqlDatabaseAdministrator;
import net.skycomposer.semanticgraph.workspaces.WorkspaceProvisioner;
import net.skycomposer.semanticgraph.workspaces.WorkspaceQuota;

/**
 * The world of the workspaces' scenarios, started once per JVM in this order: Keycloak, the gateway with token logins
 * on Keycloak's network, and the local cluster with the service account, the cluster role, and its binding of the
 * chart {@code workspace-studio}, under which the provisioner works (install-the-workspace-studio-with-its-helm-chart,
 * G8).
 */
public final class WorkspaceWorld {
    /** The group role whose members log in only with a token. */
    static final String TOKEN_GROUP = "workspace_logins";
    static final String GATEWAY_NAMESPACE = "sql-gateway-composer";
    static final String INGRESS_NAMESPACE = "ingress";
    private static WorkspaceWorld world;
    /** A failed start, answered again to every later scenario instead of starting everything once more. */
    private static RuntimeException failedStart;
    final LocalKeycloak keycloak;
    final GatewayEnvironment gateway;
    final LocalCluster cluster;
    /** The cluster as the studio's service account sees it. */
    final KubernetesClient studio;

    private WorkspaceWorld() {
        final Network network = Network.newNetwork();
        this.keycloak = new LocalKeycloak(network);
        try {
            this.gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                    SemanticGraphExtension.GATEWAY_JAR)), "WorkspacesCucumberIT", new TokenLogins(
                            LocalKeycloak.ISSUER, this.keycloak.realm(), network,
                            KeycloakIdentityProvider.DATABASE_ROLE, TOKEN_GROUP, "ws_[a-z0-9_]+"));
        } catch (final RuntimeException failed) {
            this.keycloak.close();
            throw failed;
        }
        this.cluster = new LocalCluster();
        this.studio = installTheStudiosRights(this.cluster);
    }

    /**
     * @param cluster the local cluster, which runs no pod
     * @return a client that acts as the studio's service account, with the rights the chart binds to it
     */
    private static KubernetesClient installTheStudiosRights(final LocalCluster cluster) {
        try (StudioChart chart = new StudioChart()) {
            cluster.client().namespaces().resource(new NamespaceBuilder().withNewMetadata().withName(
                    StudioChart.RELEASE).endMetadata().build()).create();
            for (final HasMetadata object : chart.render(StudioChart.values())) {
                if (Set.of("ServiceAccount", "ClusterRole", "ClusterRoleBinding", "ValidatingAdmissionPolicy",
                        "ValidatingAdmissionPolicyBinding").contains(object.getKind())) {
                    cluster.client().resource(object).create();
                }
            }
        }
        return cluster.as(StudioChart.RELEASE, StudioChart.RELEASE);
    }

    /** @return the world, started on the first call */
    public static synchronized WorkspaceWorld get() {
        if (failedStart != null) {
            throw new IllegalStateException("The world of the workspaces' scenarios did not start", failedStart);
        }
        if (world == null) {
            try {
                world = new WorkspaceWorld();
            } catch (final RuntimeException failed) {
                failedStart = failed;
                throw failed;
            }
        }
        return world;
    }

    /** Stops the cluster and Keycloak; the gateway and its database stop when the JVM ends. */
    @AfterAll
    public static synchronized void stopTheWorld() {
        if (world != null) {
            world.studio.close();
            world.cluster.close();
            world.keycloak.close();
            GatewayEnvironment.release();
            world = null;
        }
    }

    IdentityProvider identity() {
        return new KeycloakIdentityProvider(this.keycloak.server(), LocalKeycloak.REALM, LocalKeycloak.PROVISIONER,
                this.keycloak.provisionerSecret());
    }

    DatabaseAdministrator database() {
        return new PostgresqlDatabaseAdministrator(this.gateway.administrator(), this.gateway.applyLogin(),
                TOKEN_GROUP);
    }

    Cluster workspaces() {
        return new KubernetesCluster(this.studio, GATEWAY_NAMESPACE, INGRESS_NAMESPACE);
    }

    WorkspaceProvisioner provisioner(final DatabaseAdministrator database, final Cluster workspaces,
            final IdentityProvider identity) {
        return new WorkspaceProvisioner(database, workspaces, identity, WorkspaceQuota.DEFAULT,
                this.gateway.jdbcUrl());
    }

    WorkspaceProvisioner provisioner() {
        return provisioner(database(), workspaces(), identity());
    }

    /**
     * @param role         the role to log in as
     * @param clientId     the client whose token is the password
     * @param clientSecret its secret
     * @return a data source through the gateway that logs in with a fresh token of the client
     */
    DataSource tokenLogin(final String role, final String clientId, final String clientSecret) {
        return this.gateway.tokenLogin(role, this.keycloak.token(clientId, clientSecret));
    }
}
