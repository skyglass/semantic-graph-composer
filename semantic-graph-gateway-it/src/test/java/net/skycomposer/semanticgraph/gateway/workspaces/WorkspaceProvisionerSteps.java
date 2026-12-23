package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.sql.DataSource;

import io.cucumber.java.AfterAll;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.api.model.Secret;
import io.fabric8.kubernetes.api.model.networking.v1.NetworkPolicy;
import io.fabric8.kubernetes.client.KubernetesClient;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;
import net.skycomposer.semanticgraph.workspaces.Cluster;
import net.skycomposer.semanticgraph.workspaces.DatabaseAdministrator;
import net.skycomposer.semanticgraph.workspaces.KubernetesCluster;
import net.skycomposer.semanticgraph.workspaces.PostgresqlDatabaseAdministrator;
import net.skycomposer.semanticgraph.workspaces.WorkspaceLogin;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;
import net.skycomposer.semanticgraph.workspaces.WorkspaceProvisioner;
import net.skycomposer.semanticgraph.workspaces.WorkspaceQuota;

/** The glue of {@code workspace-provisioner}: the real gateway, its database as the administrator, a local cluster. */
public class WorkspaceProvisionerSteps {
    private static final String GATEWAY_NAMESPACE = "sql-gateway-composer";
    private static final String INGRESS_NAMESPACE = "ingress";
    private static GatewayEnvironment gateway;
    private static LocalCluster cluster;
    private String slug;
    private RuntimeException refusal;
    private final List<Integer> resumedSteps = new ArrayList<>();
    private Map<String, String> versionsBefore;
    private DataSource login;

    @BeforeAll
    public static void startTheGatewayAndTheCluster() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
        cluster = new LocalCluster();
    }

    @AfterAll
    public static void stopTheClusterAndTheGateway() {
        cluster.close();
        GatewayEnvironment.release();
    }

    private static KubernetesClient kubernetes() {
        return cluster.client();
    }

    private static WorkspaceProvisioner provisioner(final DatabaseAdministrator database, final Cluster workspaces) {
        return new WorkspaceProvisioner(database, workspaces, WorkspaceQuota.DEFAULT, gateway.jdbcUrl());
    }

    private static DatabaseAdministrator database() {
        return new PostgresqlDatabaseAdministrator(gateway.administrator(), gateway.applyLogin());
    }

    private static Cluster workspaces() {
        return new KubernetesCluster(kubernetes(), GATEWAY_NAMESPACE, INGRESS_NAMESPACE);
    }

    private static void provision(final String slug) {
        provisioner(database(), workspaces()).provision(slug);
    }

    @Given("the workspace {string} is requested")
    public void requested(final String requested) {
        this.slug = requested;
    }

    @When("the workspace provisioner runs")
    public void theProvisionerRuns() {
        try {
            provision(this.slug);
        } catch (final RuntimeException refused) {
            this.refusal = refused;
        }
    }

    // [at -> scn~workspaces.workspace-provisioner-create-the-schema-the-role-and-the-namespace-of-a-workspace~1]
    @Then("the schema {string} exists, owned by the role {string}")
    public void theSchemaExists(final String schema, final String role) throws SQLException {
        assertThat(this.refusal).isNull();
        assertThat(administrator("SELECT r.rolname FROM pg_namespace n JOIN pg_roles r ON r.oid = n.nspowner "
                + "WHERE n.nspname = ?", schema)).containsExactly(role);
    }

    @Then("the namespace {string} has its resource quota, its limit range, and its network policy")
    public void theNamespaceHasItsPolicies(final String namespace) {
        assertThat(kubernetes().namespaces().withName(namespace).get()).isNotNull();
        assertThat(kubernetes().resourceQuotas().inNamespace(namespace).withName("workspace").get().getSpec()
                .getHard()).containsKeys("requests.cpu", "requests.memory", "limits.cpu", "limits.memory", "pods");
        assertThat(kubernetes().limitRanges().inNamespace(namespace).withName("workspace").get()).isNotNull();
        final NetworkPolicy policy = kubernetes().network().v1().networkPolicies().inNamespace(namespace)
                .withName("workspace").get();
        assertThat(policy.getSpec().getPolicyTypes()).containsExactlyInAnyOrder("Ingress", "Egress");
        assertThat(policy.getSpec().getIngress()).singleElement().satisfies(in -> assertThat(in.getFrom())
                .singleElement().satisfies(from -> assertThat(from.getNamespaceSelector().getMatchLabels())
                        .containsEntry("kubernetes.io/metadata.name", INGRESS_NAMESPACE)));
        assertThat(policy.getSpec().getEgress()).hasSize(2).anySatisfy(out -> assertThat(out.getTo())
                .singleElement().satisfies(to -> assertThat(to.getNamespaceSelector().getMatchLabels())
                        .containsEntry("kubernetes.io/metadata.name", GATEWAY_NAMESPACE)))
                .anySatisfy(out -> assertThat(out.getPorts()).extracting(port -> port.getPort().getIntVal())
                        .containsOnly(53));
    }

    @Then("the namespace {string} keeps the login of the role {string}")
    public void theNamespaceKeepsTheLogin(final String namespace, final String role) {
        final WorkspaceLogin kept = keptLogin(namespace);
        assertThat(kept.user()).isEqualTo(role);
        assertThat(kept.url()).isEqualTo(gateway.jdbcUrl());
    }

    @Given("the workspaces {string} and {string} are provisioned")
    public void twoWorkspaces(final String first, final String second) throws SQLException {
        provision(first);
        provision(second);
        // The second workspace has a table of its own, which the first one must not read.
        final WorkspaceName other = new WorkspaceName(second);
        try (Connection connection = loginOf(other.namespace()).getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + other.schema() + ".secret_note (text varchar(40))");
        }
    }

    @When("{string} logs in through the gateway with the login its namespace keeps")
    public void logsIn(final String workspace) {
        this.slug = workspace;
        this.login = loginOf(new WorkspaceName(workspace).namespace());
    }

    // [at -> scn~workspaces.workspace-provisioner-keep-a-workspace-to-its-own-schema~1]
    @Then("it creates, writes, and reads a table in its schema {string}")
    public void itWritesItsOwnSchema(final String schema) throws SQLException {
        assertThat(writeAndRead(this.login, schema)).isEqualTo("written through the gateway");
    }

    @Then("it is refused when it reads the schema {string}")
    public void itIsRefusedOnAnotherSchema(final String schema) {
        assertThatThrownBy(() -> {
            try (Connection connection = this.login.getConnection();
                    Statement statement = connection.createStatement()) {
                statement.executeQuery("SELECT text FROM " + schema + ".secret_note").close();
            }
        }).isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
    }

    @Given("the provisioning of the workspace {string} stopped after each of its steps in turn")
    public void stoppedAfterEachStep(final String workspace) {
        this.slug = workspace;
    }

    @When("the workspace provisioner runs again each time")
    public void runsAgainEachTime() {
        // Eight steps: role, schema, grants, namespace, quota, network policy, password, login; one workspace for each.
        for (int stopBefore = 1; stopBefore <= 8; stopBefore++) {
            final String workspace = this.slug + "-" + stopBefore;
            final Stopping stopping = new Stopping(stopBefore);
            assertThatThrownBy(() -> provisioner(stopping, stopping).provision(workspace))
                    .hasMessageContaining("stopped");
            provision(workspace);
            this.resumedSteps.add(stopBefore);
        }
    }

    // [at -> scn~workspaces.workspace-provisioner-finish-a-provisioning-that-stopped~1]
    @Then("the workspace {string} is complete each time, and its login works through the gateway")
    public void completeEachTime(final String workspace) throws SQLException {
        assertThat(this.resumedSteps).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        for (final int stopBefore : this.resumedSteps) {
            final WorkspaceName name = new WorkspaceName(workspace + "-" + stopBefore);
            theSchemaExists(name.schema(), name.schema());
            theNamespaceHasItsPolicies(name.namespace());
            assertThat(writeAndRead(loginOf(name.namespace()), name.schema())).isEqualTo(
                    "written through the gateway");
        }
    }

    @Given("the workspace {string} is provisioned")
    public void provisioned(final String workspace) {
        this.slug = workspace;
        provision(workspace);
        this.versionsBefore = versions(new WorkspaceName(workspace).namespace());
    }

    @When("the workspace provisioner runs again")
    public void runsAgain() {
        provision(this.slug);
    }

    // [at -> scn~workspaces.workspace-provisioner-change-nothing-when-a-workspace-is-complete~1]
    @Then("no object of the namespace {string} changed")
    public void nothingChanged(final String namespace) {
        assertThat(versions(namespace)).isEqualTo(this.versionsBefore).hasSize(5);
    }

    @Then("the login its namespace keeps still works through the gateway")
    public void theLoginStillWorks() throws SQLException {
        final WorkspaceName name = new WorkspaceName(this.slug);
        assertThat(writeAndRead(loginOf(name.namespace()), name.schema())).isEqualTo("written through the gateway");
    }

    // [at -> scn~workspaces.workspace-provisioner-refuse-a-workspace-name-that-breaks-the-rules~1]
    @Then("it is refused with {string}")
    public void refusedWith(final String code) {
        assertThat(this.refusal).isNotNull().hasMessageStartingWith(code);
    }

    @Then("no schema, role, or namespace of it exists")
    public void nothingOfItExists() throws SQLException {
        final String lower = this.slug.toLowerCase().replace('_', '-');
        assertThat(administrator("SELECT nspname FROM pg_namespace WHERE lower(nspname) IN (?, ?)", "ws_"
                + this.slug.toLowerCase(), "ws_" + lower.replace('-', '_'))).isEmpty();
        assertThat(administrator("SELECT rolname FROM pg_roles WHERE lower(rolname) IN (?, ?)", "ws_"
                + this.slug.toLowerCase(), "ws_" + lower.replace('-', '_'))).isEmpty();
        assertThat(kubernetes().namespaces().list().getItems()).extracting(ns -> ns.getMetadata().getName())
                .noneMatch(name -> name.equalsIgnoreCase("ws-" + this.slug) || name.equals("ws-" + lower));
    }

    private static WorkspaceLogin keptLogin(final String namespace) {
        final Secret secret = kubernetes().secrets().inNamespace(namespace).withName(KubernetesCluster.LOGIN).get();
        final Map<String, String> data = secret.getData();
        return new WorkspaceLogin(decode(data.get("url")), decode(data.get("username")), decode(data.get("password")));
    }

    private static String decode(final String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static DataSource loginOf(final String namespace) {
        final WorkspaceLogin kept = keptLogin(namespace);
        return gateway.login(kept.user(), kept.password());
    }

    private static String writeAndRead(final DataSource login, final String schema) throws SQLException {
        try (Connection connection = login.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + schema + ".note (text varchar(40))");
            statement.execute("INSERT INTO " + schema + ".note VALUES ('written through the gateway')");
            try (ResultSet rows = statement.executeQuery("SELECT text FROM " + schema + ".note LIMIT 1")) {
                return rows.next() ? rows.getString(1) : null;
            }
        }
    }

    private static List<String> administrator(final String query, final String... names) throws SQLException {
        try (Connection connection = gateway.administrator().getConnection();
                PreparedStatement statement = connection.prepareStatement(query)) {
            for (int i = 0; i < names.length; i++) {
                statement.setString(i + 1, names[i]);
            }
            final List<String> found = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    found.add(rows.getString(1));
                }
            }
            return found;
        }
    }

    private static Map<String, String> versions(final String namespace) {
        final List<HasMetadata> objects = List.of(kubernetes().namespaces().withName(namespace).get(),
                kubernetes().resourceQuotas().inNamespace(namespace).withName("workspace").get(),
                kubernetes().limitRanges().inNamespace(namespace).withName("workspace").get(),
                kubernetes().network().v1().networkPolicies().inNamespace(namespace).withName("workspace").get(),
                kubernetes().secrets().inNamespace(namespace).withName(KubernetesCluster.LOGIN).get());
        final java.util.TreeMap<String, String> versions = new java.util.TreeMap<>();
        for (final HasMetadata object : objects) {
            // The generation counts the changes of an object's specification; the quota controller writes the quota's
            // status after it is created, which changes only its resource version. Objects without a generation keep
            // their resource version.
            final Long generation = object.getMetadata().getGeneration();
            versions.put(object.getKind(), object.getMetadata().getUid() + "/" + (generation != null ? "generation "
                    + generation : object.getMetadata().getResourceVersion()));
        }
        return versions;
    }

    /** The real database and cluster, stopped once before the given step, as a crash would stop them. */
    private static final class Stopping implements DatabaseAdministrator, Cluster {
        private final int stopBefore;
        private final DatabaseAdministrator database = database();
        private final Cluster workspaces = workspaces();
        private int step;

        Stopping(final int stopBefore) {
            this.stopBefore = stopBefore;
        }

        private void next(final Runnable action) {
            this.step++;
            if (this.step == this.stopBefore) {
                throw new IllegalStateException("stopped before step " + this.step);
            }
            action.run();
        }

        private <T> void next(final Consumer<T> action, final T value) {
            next(() -> action.accept(value));
        }

        @Override
        public void ensureRole(final WorkspaceName workspace) {
            next(this.database::ensureRole, workspace);
        }

        @Override
        public void ensureSchema(final WorkspaceName workspace) {
            next(this.database::ensureSchema, workspace);
        }

        @Override
        public void ensureGrants(final WorkspaceName workspace) {
            next(this.database::ensureGrants, workspace);
        }

        @Override
        public void setPassword(final WorkspaceName workspace, final String password) {
            next(() -> this.database.setPassword(workspace, password));
        }

        @Override
        public void ensureNamespace(final WorkspaceName workspace) {
            next(this.workspaces::ensureNamespace, workspace);
        }

        @Override
        public void ensureQuota(final WorkspaceName workspace, final WorkspaceQuota quota) {
            next(() -> this.workspaces.ensureQuota(workspace, quota));
        }

        @Override
        public void ensureNetworkPolicy(final WorkspaceName workspace) {
            next(this.workspaces::ensureNetworkPolicy, workspace);
        }

        @Override
        public boolean hasLogin(final WorkspaceName workspace) {
            return this.workspaces.hasLogin(workspace);
        }

        @Override
        public void keepLogin(final WorkspaceName workspace, final WorkspaceLogin login) {
            next(() -> this.workspaces.keepLogin(workspace, login));
        }
    }
}
