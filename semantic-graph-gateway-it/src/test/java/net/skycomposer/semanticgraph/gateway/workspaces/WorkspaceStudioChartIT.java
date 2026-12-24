package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;

import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.api.model.apps.Deployment;
import io.fabric8.kubernetes.api.model.rbac.ClusterRole;
import io.fabric8.kubernetes.api.model.rbac.PolicyRule;

/**
 * The chart {@code workspace-studio} without a cluster: it lints, renders no secret, refuses to render without the
 * names of its Secrets, and grants the studio only what the provisioner creates (install-the-workspace-studio-with-its-helm-chart).
 */
class WorkspaceStudioChartIT {
    private static StudioChart chart;

    @BeforeAll
    static void startHelm() {
        chart = new StudioChart();
    }

    @AfterAll
    static void stopHelm() {
        chart.close();
    }

    @Test
    void lintsWithTheValuesOfAnInstallation() {
        final ExecResult lint = chart.lint(StudioChart.values());
        assertThat(lint.getExitCode()).as(lint.getStdout() + lint.getStderr()).isZero();
    }

    @Test
    void rendersNoSecretAndReadsEverySecretFromTheNamedSecrets() {
        final List<HasMetadata> objects = chart.render(StudioChart.values());
        assertThat(objects).extracting(HasMetadata::getKind).containsExactlyInAnyOrder("ServiceAccount",
                "ClusterRole", "ClusterRoleBinding", "Service", "Deployment", "ValidatingAdmissionPolicy",
                "ValidatingAdmissionPolicyBinding", "Middleware");
        final Deployment deployment = (Deployment) objects.stream().filter(Deployment.class::isInstance).findFirst()
                .orElseThrow();
        final Map<String, String> secrets = deployment.getSpec().getTemplate().getSpec().getContainers().get(0)
                .getEnv().stream().filter(variable -> variable.getValueFrom() != null).collect(Collectors.toMap(
                        variable -> variable.getName(), variable -> variable.getValueFrom().getSecretKeyRef()
                                .getName() + "/" + variable.getValueFrom().getSecretKeyRef().getKey()));
        assertThat(secrets).containsExactlyInAnyOrderEntriesOf(Map.of("STUDIO_KEYCLOAK_CLIENTSECRET",
                "studio-keycloak/client-secret", "STUDIO_KEYCLOAK_PROVISIONERSECRET",
                "studio-keycloak/provisioner-secret", "STUDIO_DATABASE_PASSWORD", "studio-database/password"));
        assertThat(deployment.getSpec().getTemplate().getSpec().getContainers().get(0).getEnv()).filteredOn(
                variable -> variable.getName().contains("SECRET") || variable.getName().contains("PASSWORD"))
                .hasSize(3).allSatisfy(variable -> assertThat(variable.getValue()).isNull());
    }

    @Test
    void keepsTheStudiosSecretsToTheNamespacesOfWorkspaces() {
        final HasMetadata policy = chart.render(StudioChart.values()).stream().filter(object -> object.getKind()
                .equals("ValidatingAdmissionPolicy")).findFirst().orElseThrow();
        final String rendered = io.fabric8.kubernetes.client.utils.Serialization.asYaml(policy);
        assertThat(rendered).contains("system:serviceaccount:workspace-studio:workspace-studio",
                "semanticgraph.skycomposer.net/workspace", "CREATE", "DELETE", "secrets");
    }

    @Test
    void asksTheStudiosGateBeforeAWorkspacesAddressAndReplacesTheCookies() {
        final HasMetadata middleware = chart.render(StudioChart.values()).stream().filter(object -> object.getKind()
                .equals("Middleware")).findFirst().orElseThrow();
        assertThat(io.fabric8.kubernetes.client.utils.Serialization.asYaml(middleware)).contains(
                "address: \"http://workspace-studio.workspace-studio.svc.cluster.local/_studio/gate\"", "- \"Cookie\"");
        final Map<String, String> values = StudioChart.values();
        values.remove("gate.studioUrl");
        assertThat(chart.template(values).getStderr()).contains("gate.studioUrl is the studio's own address");
    }

    @Test
    void refusesToRenderWithoutTheNamesOfItsSecrets() {
        for (final String secret : List.of("keycloak.existingSecret", "database.existingSecret")) {
            final Map<String, String> values = StudioChart.values();
            values.remove(secret);
            final ExecResult rendered = chart.template(values);
            assertThat(rendered.getExitCode()).as(secret).isNotZero();
            assertThat(rendered.getStderr()).contains(secret + " names the Secret");
        }
    }

    @Test
    void grantsTheStudioOnlyWhatTheProvisionerCreates() {
        final ClusterRole role = (ClusterRole) chart.render(StudioChart.values()).stream().filter(
                ClusterRole.class::isInstance).findFirst().orElseThrow();
        assertThat(role.getRules()).extracting(rule -> String.join(",", rule.getApiGroups()) + ":" + String.join(",",
                rule.getResources()) + ":" + String.join(",", rule.getVerbs())).containsExactlyInAnyOrder(
                        ":namespaces,resourcequotas,limitranges:get,create", ":secrets:create,delete",
                        "networking.k8s.io:networkpolicies:get,create");
        assertThat(role.getRules()).flatExtracting(PolicyRule::getVerbs).doesNotContain("list", "watch", "update",
                "patch", "*");
        assertThat(role.getRules()).filteredOn(rule -> rule.getResources().contains("secrets")).flatExtracting(
                PolicyRule::getVerbs).doesNotContain("get");
        assertThat(role.getRules()).flatExtracting(PolicyRule::getResources).doesNotContainAnyElementsOf(Set.of(
                "deployments", "pods", "roles", "rolebindings", "*"));
    }
}
