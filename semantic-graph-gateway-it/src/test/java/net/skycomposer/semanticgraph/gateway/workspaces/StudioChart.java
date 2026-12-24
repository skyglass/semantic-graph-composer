package net.skycomposer.semanticgraph.gateway.workspaces;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;

/**
 * The Helm chart {@code workspace-studio}, rendered, linted, and installed by Helm in a container of its own, so the
 * developer's machine needs no Helm (install-the-workspace-studio-with-its-helm-chart, G3).
 */
public final class StudioChart implements AutoCloseable {
    /** Helm 3.19.0, pinned by its digest. */
    private static final DockerImageName HELM = DockerImageName.parse(
            "docker.io/alpine/helm@sha256:e4e787415a4964fc6559cba60ed13f7b46e435c2f91529894bca7a7a33a0841e");
    /** The chart's sources, from the module's directory, where Failsafe runs. */
    public static final Path SOURCES = Path.of("../semantic-graph-studio/src/main/helm/workspace-studio");
    /** The release, its namespace, and its service account in the tests. */
    public static final String RELEASE = "workspace-studio";
    private final GenericContainer<?> helm;

    /** Starts Helm without a cluster: enough to lint and render the chart. */
    public StudioChart() {
        this(null, null);
    }

    /**
     * @param network    the network on which Helm reaches the cluster, or {@code null}
     * @param kubeconfig the cluster's kubeconfig as Helm reaches it, or {@code null}
     */
    @SuppressWarnings("resource")
    public StudioChart(final Network network, final String kubeconfig) {
        this.helm = new GenericContainer<>(HELM).withCreateContainerCmdModifier(command -> command.withEntrypoint(
                "sleep")).withCommand("3600").withCopyFileToContainer(MountableFile.forHostPath(SOURCES), "/chart");
        if (network != null) {
            this.helm.withNetwork(network);
        }
        if (kubeconfig != null) {
            this.helm.withCopyToContainer(Transferable.of(kubeconfig, 0600), "/root/.kube/config");
        }
        this.helm.start();
    }

    /**
     * @return values with which the chart renders: every address and the names of the two Secrets, no secret value
     */
    public static Map<String, String> values() {
        final Map<String, String> values = new LinkedHashMap<>();
        values.put("image.tag", "test");
        values.put("gatewayUrl", "jdbc:sgc://gateway.sql-gateway-composer:5433/workspaces");
        values.put("applicationDomain", "apps.studio.example");
        values.put("gate.studioUrl", "http://studio.example");
        values.put("keycloak.issuer", "http://keycloak:8080/realms/workspaces");
        values.put("keycloak.server", "http://keycloak:8080");
        values.put("keycloak.existingSecret", "studio-keycloak");
        values.put("database.url", "jdbc:postgresql://database:5432/workspaces");
        values.put("database.user", "workspace_admin");
        values.put("database.applyLogin", "sgc_apply");
        values.put("database.existingSecret", "studio-database");
        values.put("networkPolicy.egress[0].to[0].namespaceSelector.matchLabels.kubernetes\\.io/metadata\\.name",
                "sql-gateway-composer");
        values.put("networkPolicy.egress[0].ports[0].port", "5433");
        values.put("networkPolicy.egress[1].to[0].ipBlock.cidr", "192.0.2.10/32");
        values.put("networkPolicy.egress[1].ports[0].port", "8080");
        values.put("networkPolicy.apiServer.cidr", "192.0.2.1/32");
        return values;
    }

    /**
     * @param values the values, each given with {@code --set}
     * @return Helm's answer to {@code helm lint}
     */
    public ExecResult lint(final Map<String, String> values) {
        return helm(values, "lint", "/chart");
    }

    /**
     * @param values the values
     * @return Helm's answer to {@code helm template}, the rendered manifests in its output
     */
    public ExecResult template(final Map<String, String> values) {
        return helm(values, "template", RELEASE, "/chart", "--namespace", RELEASE);
    }

    /**
     * @param values the values
     * @return the rendered objects
     */
    public List<HasMetadata> render(final Map<String, String> values) {
        final ExecResult rendered = template(values);
        if (rendered.getExitCode() != 0) {
            throw new IllegalStateException("The chart did not render: " + rendered.getStderr());
        }
        try (KubernetesClient offline = new KubernetesClientBuilder().build()) {
            return offline.load(new ByteArrayInputStream(rendered.getStdout().getBytes(StandardCharsets.UTF_8)))
                    .items();
        }
    }

    /**
     * @param values the values
     * @return Helm's answer to {@code helm install}, which waits until the studio is ready
     */
    public ExecResult install(final Map<String, String> values) {
        return helm(values, "install", RELEASE, "/chart", "--namespace", RELEASE, "--wait", "--timeout", "5m");
    }

    private ExecResult helm(final Map<String, String> values, final String... arguments) {
        final List<String> command = new ArrayList<>(List.of("helm"));
        command.addAll(List.of(arguments));
        values.forEach((name, value) -> command.addAll(List.of("--set", name + "=" + value)));
        try {
            return this.helm.execInContainer(command.toArray(String[]::new));
        } catch (final IOException failed) {
            throw new IllegalStateException("Helm did not run", failed);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Helm was interrupted", interrupted);
        }
    }

    @Override
    public void close() {
        this.helm.stop();
    }
}
