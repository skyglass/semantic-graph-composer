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
import java.util.TreeMap;

import javax.sql.DataSource;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.api.model.NamespaceBuilder;
import io.fabric8.kubernetes.api.model.Secret;
import io.fabric8.kubernetes.api.model.SecretBuilder;
import io.fabric8.kubernetes.api.model.networking.v1.NetworkPolicy;
import io.fabric8.kubernetes.api.model.apps.DeploymentBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import net.skycomposer.semanticgraph.workspaces.Cluster;
import net.skycomposer.semanticgraph.workspaces.DatabaseAdministrator;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.KubernetesCluster;
import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceClient;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;
import net.skycomposer.semanticgraph.workspaces.WorkspaceQuota;

/** The glue of {@code workspace-provisioner}: the real gateway with token logins, Keycloak, a local cluster. */
public class WorkspaceProvisionerSteps {
    static final String WRITTEN = "written through the gateway";
    private String slug;
    private RuntimeException refusal;
    private final List<Integer> resumedSteps = new ArrayList<>();
    private Map<String, String> versionsBefore;
    private DataSource login;
    private SQLException loginRefusal;
    private String keptSecret;
    private final List<Integer> secretAnswers = new ArrayList<>();

    private static WorkspaceWorld world() {
        return WorkspaceWorld.get();
    }

    static KubernetesClient kubernetes() {
        return world().cluster.client();
    }

    static void provision(final String slug) {
        world().provisioner().provision(slug);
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

    @Given("the cluster has the service account, the cluster role, and its binding of the chart {string}")
    public void theChartsRights(final String chart) {
        assertThat(kubernetes().serviceAccounts().inNamespace(chart).withName(chart).get()).isNotNull();
        assertThat(kubernetes().rbac().clusterRoleBindings().withName(chart + "-provisioner").get().getSubjects())
                .singleElement().satisfies(subject -> assertThat(subject.getName()).isEqualTo(chart));
    }

    @When("the studio's service account creates a deployment in the namespace {string}")
    public void theStudioCreatesADeployment(final String namespace) {
        try {
            world().studio.apps().deployments().inNamespace(namespace).resource(new DeploymentBuilder()
                    .withNewMetadata().withName("not-the-studios").endMetadata().withNewSpec().withNewSelector()
                    .addToMatchLabels("app", "x").endSelector().withNewTemplate().withNewMetadata().addToLabels("app",
                            "x").endMetadata().withNewSpec().addNewContainer().withName("x").withImage("x")
                    .endContainer().endSpec().endTemplate().endSpec().build()).create();
        } catch (final KubernetesClientException refused) {
            this.refusal = refused;
        }
    }

    @Given("the namespace {string} keeps the Secret {string}")
    public void theNamespaceKeepsTheSecret(final String namespace, final String secret) {
        if (kubernetes().namespaces().withName(namespace).get() == null) {
            kubernetes().namespaces().resource(new NamespaceBuilder().withNewMetadata().withName(namespace)
                    .endMetadata().build()).create();
        }
        if (kubernetes().secrets().inNamespace(namespace).withName(secret).get() == null) {
            kubernetes().secrets().inNamespace(namespace).resource(new SecretBuilder().withNewMetadata()
                    .withName(secret).endMetadata().withStringData(Map.of("password", "generated")).build())
                    .create();
        }
        this.keptSecret = kubernetes().secrets().inNamespace(namespace).withName(secret).get().getMetadata()
                .getResourceVersion();
    }

    @When("the studio's service account reads, creates, and deletes a Secret in the namespaces {string} and {string}")
    public void theStudioTouchesSecrets(final String gateway, final String system) {
        final KubernetesClient studio = world().studio;
        if (kubernetes().secrets().inNamespace(system).withName("gateway-login").get() == null) {
            kubernetes().secrets().inNamespace(system).resource(new SecretBuilder().withNewMetadata().withName(
                    "gateway-login").endMetadata().withStringData(Map.of("password", "generated")).build()).create();
        }
        for (final String namespace : List.of(gateway, system)) {
            this.secretAnswers.add(answer(() -> studio.secrets().inNamespace(namespace).withName("gateway-login")
                    .get()));
            this.secretAnswers.add(answer(() -> studio.secrets().inNamespace(namespace).resource(new SecretBuilder()
                    .withNewMetadata().withName("not-the-studios").endMetadata().build()).create()));
            this.secretAnswers.add(answer(() -> studio.secrets().inNamespace(namespace).withName("gateway-login")
                    .delete()));
        }
    }

    private static Integer answer(final Runnable call) {
        try {
            call.run();
            return 200;
        } catch (final KubernetesClientException refused) {
            return refused.getCode();
        }
    }

    // [at -> scn~workspaces.workspace-provisioner-keep-the-studios-secrets-to-the-namespaces-of-workspaces~1]
    @Then("the cluster refuses each of them as forbidden")
    public void eachRefused() {
        assertThat(this.secretAnswers).hasSize(6).containsOnly(403);
    }

    @Then("the Secret {string} of the namespace {string} is unchanged")
    public void theSecretIsUnchanged(final String secret, final String namespace) {
        assertThat(kubernetes().secrets().inNamespace(namespace).withName(secret).get().getMetadata()
                .getResourceVersion()).isEqualTo(this.keptSecret);
    }

    // [at -> scn~workspaces.workspace-provisioner-keep-the-studio-to-the-rights-of-its-chart~1]
    @Then("the cluster refuses it as forbidden")
    public void refusedAsForbidden() {
        assertThat(this.refusal).isInstanceOfSatisfying(KubernetesClientException.class,
                refused -> assertThat(refused.getCode()).isEqualTo(403));
    }

    @Then("the cluster refuses the studio's service account the list of the secrets of the namespace {string}")
    public void refusedTheSecrets(final String namespace) {
        assertThatThrownBy(() -> world().studio.secrets().inNamespace(namespace).list()).isInstanceOfSatisfying(
                KubernetesClientException.class, refused -> assertThat(refused.getCode()).isEqualTo(403));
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
                        .containsEntry("kubernetes.io/metadata.name", WorkspaceWorld.INGRESS_NAMESPACE)));
        assertThat(policy.getSpec().getEgress()).hasSize(2).anySatisfy(out -> assertThat(out.getTo())
                .singleElement().satisfies(to -> assertThat(to.getNamespaceSelector().getMatchLabels())
                        .containsEntry("kubernetes.io/metadata.name", WorkspaceWorld.GATEWAY_NAMESPACE)))
                .anySatisfy(out -> assertThat(out.getPorts()).extracting(port -> port.getPort().getIntVal())
                        .containsOnly(53));
    }

    @Then("the namespace {string} keeps the client of the role {string}")
    public void theNamespaceKeepsTheClient(final String namespace, final String role) {
        final WorkspaceClient kept = keptClient(namespace);
        assertThat(kept.role()).isEqualTo(role);
        assertThat(kept.clientId()).isEqualTo("ws-" + namespace.substring(3) + "-app");
        assertThat(kept.gatewayUrl()).isEqualTo(world().gateway.jdbcUrl());
        assertThat(kubernetes().secrets().inNamespace(namespace).withName(KubernetesCluster.PASSWORD_LOGIN).get())
                .isNull();
    }

    @Given("the workspaces {string} and {string} are provisioned")
    public void twoWorkspaces(final String first, final String second) throws SQLException {
        provision(first);
        provision(second);
        // The second workspace has a table of its own, which the first one must not read.
        final WorkspaceName other = new WorkspaceName(second);
        try (Connection connection = tokenLoginOf(other.namespace()).getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + other.schema() + ".secret_note (text varchar(40))");
        }
    }

    @When("{string} logs in through the gateway with a token of the client its namespace keeps")
    public void logsIn(final String workspace) {
        this.slug = workspace;
        this.login = tokenLoginOf(new WorkspaceName(workspace).namespace());
    }

    // [at -> scn~workspaces.workspace-provisioner-keep-a-workspace-to-its-own-schema~1]
    @Then("it creates, writes, and reads a table in its schema {string}")
    public void itWritesItsOwnSchema(final String schema) throws SQLException {
        assertThat(writeAndRead(this.login, schema)).isEqualTo(WRITTEN);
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

    @When("a token of the client {string} logs in through the gateway as the role {string}")
    public void anotherClientsToken(final String client, final String role) {
        final String namespace = "ws-" + client.substring(3, client.length() - 4);
        final WorkspaceClient kept = keptClient(namespace);
        try (Connection connection = world().tokenLogin(role, kept.clientId(), kept.clientSecret())
                .getConnection()) {
            connection.createStatement().executeQuery("SELECT 1").close();
        } catch (final SQLException refused) {
            this.loginRefusal = refused;
        }
    }

    // [at -> scn~workspaces.workspace-provisioner-refuse-a-token-of-another-workspaces-client~1]
    @Then("the login is refused")
    public void theLoginIsRefused() {
        assertThat((Throwable) this.loginRefusal).isNotNull();
    }

    @Given("the workspace {string} was provisioned with a password by an earlier version")
    public void provisionedByAnEarlierVersion(final String workspace) throws SQLException {
        this.slug = workspace;
        final WorkspaceName name = new WorkspaceName(workspace);
        try (Connection connection = world().gateway.administrator().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE ROLE " + name.schema() + " LOGIN PASSWORD 'an-earlier-generated-password'");
            statement.execute("CREATE SCHEMA " + name.schema() + " AUTHORIZATION " + name.schema());
        }
        // Labelled as every version since GH-73 labels the namespaces it creates.
        kubernetes().namespaces().resource(new NamespaceBuilder().withNewMetadata().withName(name.namespace())
                .addToLabels("semanticgraph.skycomposer.net/workspace", name.slug()).endMetadata().build()).create();
        kubernetes().secrets().inNamespace(name.namespace()).resource(new SecretBuilder().withNewMetadata()
                .withName(KubernetesCluster.PASSWORD_LOGIN).endMetadata().withStringData(Map.of("username",
                        name.schema(), "password", "an-earlier-generated-password")).build()).create();
    }

    // [at -> scn~workspaces.workspace-provisioner-convert-a-workspace-of-an-earlier-version~1]
    @Then("the role {string} has no password, and the namespace {string} keeps no Secret {string}")
    public void noPassword(final String role, final String namespace, final String secret) throws SQLException {
        assertThat(this.refusal).isNull();
        assertThat(administrator("SELECT rolname FROM pg_authid WHERE rolname = ? AND rolpassword IS NULL "
                + "AND rolcanlogin", role)).containsExactly(role);
        assertThat(kubernetes().secrets().inNamespace(namespace).withName(secret).get()).isNull();
    }

    @Then("a token of the client its namespace keeps logs in through the gateway")
    public void aTokenLogsIn() throws SQLException {
        final WorkspaceName name = new WorkspaceName(this.slug);
        assertThat(writeAndRead(tokenLoginOf(name.namespace()), name.schema())).isEqualTo(WRITTEN);
    }

    @Given("the provisioning of the workspace {string} stopped after each of its steps in turn")
    public void stoppedAfterEachStep(final String workspace) {
        this.slug = workspace;
    }

    @When("the workspace provisioner runs again each time")
    public void runsAgainEachTime() {
        // Nine steps: client, role, schema, grants, namespace, quota, network policy, kept client, password login.
        for (int stopBefore = 1; stopBefore <= 9; stopBefore++) {
            final String workspace = this.slug + "-" + stopBefore;
            final Stopping stopping = new Stopping(stopBefore);
            assertThatThrownBy(() -> world().provisioner(stopping, stopping, stopping).provision(workspace))
                    .hasMessageContaining("stopped");
            provision(workspace);
            this.resumedSteps.add(stopBefore);
        }
    }

    // [at -> scn~workspaces.workspace-provisioner-finish-a-provisioning-that-stopped~1]
    @Then("the workspace {string} is complete each time, and its token logs in through the gateway")
    public void completeEachTime(final String workspace) throws SQLException {
        assertThat(this.resumedSteps).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9);
        for (final int stopBefore : this.resumedSteps) {
            final WorkspaceName name = new WorkspaceName(workspace + "-" + stopBefore);
            theSchemaExists(name.schema(), name.schema());
            theNamespaceHasItsPolicies(name.namespace());
            assertThat(writeAndRead(tokenLoginOf(name.namespace()), name.schema())).isEqualTo(WRITTEN);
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

    @Given("the workspace {string} was provisioned with the rights of the earlier studio, which read Secrets")
    public void provisionedByTheEarlierStudio(final String workspace) {
        this.slug = workspace;
        // The cluster's administrator has every right the studio of GH-83 had, reading Secrets included.
        world().provisioner(world().database(), new KubernetesCluster(kubernetes(), WorkspaceWorld.GATEWAY_NAMESPACE,
                WorkspaceWorld.INGRESS_NAMESPACE), world().identity()).provision(workspace);
        this.versionsBefore = versions(new WorkspaceName(workspace).namespace());
    }

    // [at -> scn~workspaces.workspace-provisioner-finish-a-workspace-an-earlier-studio-provisioned~1]
    // [at -> scn~workspaces.workspace-provisioner-change-nothing-when-a-workspace-is-complete~1]
    @Then("no object of the namespace {string} changed")
    public void nothingChanged(final String namespace) {
        assertThat(versions(namespace)).isEqualTo(this.versionsBefore).hasSize(5);
    }

    @Then("a token of the client its namespace keeps still logs in through the gateway")
    public void theTokenStillLogsIn() throws SQLException {
        aTokenLogsIn();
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

    static WorkspaceClient keptClient(final String namespace) {
        final Secret secret = kubernetes().secrets().inNamespace(namespace).withName(KubernetesCluster.CLIENT).get();
        final Map<String, String> data = secret.getData();
        return new WorkspaceClient(decode(data.get("client-id")), decode(data.get("client-secret")), decode(data.get(
                "token-endpoint")), decode(data.get("url")), decode(data.get("username")));
    }

    private static String decode(final String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    /** @return a data source through the gateway that logs in as the workspace with a token of the client it keeps */
    static DataSource tokenLoginOf(final String namespace) {
        final WorkspaceClient kept = keptClient(namespace);
        return world().tokenLogin(kept.role(), kept.clientId(), kept.clientSecret());
    }

    static String writeAndRead(final DataSource login, final String schema) throws SQLException {
        try (Connection connection = login.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + schema + ".note (text varchar(40))");
            statement.execute("INSERT INTO " + schema + ".note VALUES ('" + WRITTEN + "')");
            try (ResultSet rows = statement.executeQuery("SELECT text FROM " + schema + ".note LIMIT 1")) {
                return rows.next() ? rows.getString(1) : null;
            }
        }
    }

    static List<String> administrator(final String query, final String... names) throws SQLException {
        try (Connection connection = world().gateway.administrator().getConnection();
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
                kubernetes().secrets().inNamespace(namespace).withName(KubernetesCluster.CLIENT).get());
        final TreeMap<String, String> versions = new TreeMap<>();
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

    /** The real identity provider, database, and cluster, stopped once before the given step, as a crash would. */
    private static final class Stopping implements IdentityProvider, DatabaseAdministrator, Cluster {
        private final int stopBefore;
        private final IdentityProvider identity = world().identity();
        private final DatabaseAdministrator database = world().database();
        private final Cluster workspaces = world().workspaces();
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

        @Override
        public java.util.Optional<WorkspaceName> workspaceOwnedBy(final Person person) {
            return this.identity.workspaceOwnedBy(person);
        }

        @Override
        public boolean claim(final WorkspaceName workspace, final Person person) {
            return this.identity.claim(workspace, person);
        }

        @Override
        public void ensureClient(final WorkspaceName workspace) {
            next(() -> this.identity.ensureClient(workspace));
        }

        @Override
        public WorkspaceClient client(final WorkspaceName workspace) {
            return this.identity.client(workspace);
        }

        @Override
        public void ensureRole(final WorkspaceName workspace) {
            next(() -> this.database.ensureRole(workspace));
        }

        @Override
        public void ensureSchema(final WorkspaceName workspace) {
            next(() -> this.database.ensureSchema(workspace));
        }

        @Override
        public void ensureGrants(final WorkspaceName workspace) {
            next(() -> this.database.ensureGrants(workspace));
        }

        @Override
        public void ensureNamespace(final WorkspaceName workspace) {
            next(() -> this.workspaces.ensureNamespace(workspace));
        }

        @Override
        public void ensureQuota(final WorkspaceName workspace, final WorkspaceQuota quota) {
            next(() -> this.workspaces.ensureQuota(workspace, quota));
        }

        @Override
        public void ensureNetworkPolicy(final WorkspaceName workspace) {
            next(() -> this.workspaces.ensureNetworkPolicy(workspace));
        }

        @Override
        public void keepClient(final WorkspaceName workspace, final WorkspaceClient client) {
            next(() -> this.workspaces.keepClient(workspace, client));
        }

        @Override
        public void removePasswordLogin(final WorkspaceName workspace) {
            next(() -> this.workspaces.removePasswordLogin(workspace));
        }
    }
}
