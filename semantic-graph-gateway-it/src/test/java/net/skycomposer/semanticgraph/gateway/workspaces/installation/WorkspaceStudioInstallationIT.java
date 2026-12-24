package net.skycomposer.semanticgraph.gateway.workspaces.installation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import io.fabric8.kubernetes.api.model.NamespaceBuilder;
import io.fabric8.kubernetes.api.model.SecretBuilder;
import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import io.fabric8.kubernetes.client.LocalPortForward;
import net.skycomposer.semanticgraph.gateway.workspaces.StudioChart;

/**
 * The chart {@code workspace-studio} installed on a k3s cluster with a node: the studio's pod becomes ready, and its
 * admin UI sends a request without a login to Keycloak (install-the-workspace-studio-with-its-helm-chart, G1). A node
 * needs the cpuset cgroup: the Failsafe execution {@code installed-studio} runs it in the daily CI, and locally where
 * the user's cgroups are delegated; elsewhere it is skipped with that reason.
 */
class WorkspaceStudioInstallationIT {
    private static final DockerImageName K3S = DockerImageName.parse("docker.io/rancher/k3s:v1.31.4-k3s1");
    private static final String IMAGE = "docker.io/library/workspace-studio";
    private static final String ISSUER = "http://keycloak.example:8080/realms/workspaces";
    private static Network network;
    private static GenericContainer<?> k3s;
    private static KubernetesClient cluster;
    private static StudioChart chart;
    private static ExecResult installed;

    @BeforeAll
    @SuppressWarnings("resource")
    static void install() throws IOException, InterruptedException {
        network = Network.newNetwork();
        k3s = new GenericContainer<>(K3S).withPrivilegedMode(true).withNetwork(network).withNetworkAliases("k3s")
                .withTmpFs(Map.of("/run", "", "/var/run", "")).withExposedPorts(6443).withCommand("server",
                        "--disable=traefik,metrics-server,servicelb", "--tls-san=k3s", "--tls-san=localhost")
                .waitingFor(Wait.forLogMessage(".*(Node controller sync successful|cpuset).*", 1)
                        .withStartupTimeout(Duration.ofMinutes(3)));
        k3s.start();
        Assumptions.assumeFalse(k3s.getLogs().contains("cpuset"), "A k3s node needs the cpuset cgroup, which this "
                + "machine's container runtime does not delegate: run it in the daily CI, or delegate the cgroups "
                + "of the user (doc/developer_guide.md, \"Trying the admin UI locally\").");
        final String kubeconfig = k3s.copyFileFromContainer("/etc/rancher/k3s/k3s.yaml", stream -> new String(stream
                .readAllBytes(), StandardCharsets.UTF_8));
        cluster = new KubernetesClientBuilder().withConfig(Config.fromKubeconfig(kubeconfig.replace(
                "https://127.0.0.1:6443", "https://localhost:" + k3s.getMappedPort(6443)))).build();
        importTheStudiosImage();
        cluster.namespaces().resource(new NamespaceBuilder().withNewMetadata().withName(StudioChart.RELEASE)
                .endMetadata().build()).create();
        for (final Map.Entry<String, Map<String, String>> secret : Map.of("studio-keycloak", Map.of("client-secret",
                "generated-client-secret", "provisioner-secret", "generated-provisioner-secret"), "studio-database", Map
                        .of("password", "generated-password")).entrySet()) {
            cluster.secrets().inNamespace(StudioChart.RELEASE).resource(new SecretBuilder().withNewMetadata()
                    .withName(secret.getKey()).endMetadata().withStringData(secret.getValue()).build()).create();
        }
        chart = new StudioChart(network, kubeconfig.replace("https://127.0.0.1:6443", "https://k3s:6443"));
        final Map<String, String> values = StudioChart.values();
        values.put("image.repository", IMAGE);
        values.put("keycloak.issuer", ISSUER);
        installed = chart.install(values);
    }

    private static void importTheStudiosImage() throws IOException, InterruptedException {
        final Path jar;
        try (Stream<Path> built = Files.list(Path.of("../semantic-graph-studio/target"))) {
            jar = built.filter(path -> path.getFileName().toString().endsWith("-exec.jar")).findFirst().orElseThrow(
                    () -> new IllegalStateException("Build semantic-graph-studio first: its -exec.jar is missing"));
        }
        new ImageFromDockerfile(IMAGE + ":test", false).withFileFromPath("Dockerfile", Path.of(
                "../semantic-graph-studio/src/main/docker/Dockerfile")).withFileFromPath("workspace-studio.jar", jar)
                .get();
        final Path tar = Files.createTempFile("workspace-studio", ".tar");
        try (InputStream saved = DockerClientFactory.instance().client().saveImageCmd(IMAGE).withTag("test").exec()) {
            Files.copy(saved, tar, StandardCopyOption.REPLACE_EXISTING);
        }
        k3s.copyFileToContainer(MountableFile.forHostPath(tar), "/tmp/workspace-studio.tar");
        final ExecResult imported = k3s.execInContainer("ctr", "--namespace", "k8s.io", "images", "import",
                "/tmp/workspace-studio.tar");
        assertThat(imported.getExitCode()).as(imported.getStderr()).isZero();
        Files.delete(tar);
    }

    @AfterAll
    static void uninstall() {
        if (chart != null) {
            chart.close();
        }
        if (cluster != null) {
            cluster.close();
        }
        if (k3s != null) {
            k3s.stop();
        }
        if (network != null) {
            network.close();
        }
    }

    @Test
    void theStudiosPodBecomesReady() {
        assertThat(installed.getExitCode()).as(installed.getStdout() + installed.getStderr()).isZero();
        assertThat(cluster.apps().deployments().inNamespace(StudioChart.RELEASE).withName(StudioChart.RELEASE).get()
                .getStatus().getReadyReplicas()).isEqualTo(1);
    }

    @Test
    void theAdminUiSendsARequestWithoutALoginToKeycloak() throws IOException, InterruptedException {
        assertThat(installed.getExitCode()).isZero();
        final HttpClient browser = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        try (LocalPortForward studio = cluster.services().inNamespace(StudioChart.RELEASE).withName(
                StudioChart.RELEASE).portForward(80)) {
            final String base = "http://localhost:" + studio.getLocalPort();
            final HttpResponse<Void> first = browser.send(HttpRequest.newBuilder(URI.create(base + "/")).header(
                    "Accept", "text/html").build(), HttpResponse.BodyHandlers.discarding());
            assertThat(first.statusCode()).isEqualTo(302);
            final String login = first.headers().firstValue("Location").orElseThrow();
            final HttpResponse<Void> second = browser.send(HttpRequest.newBuilder(URI.create(base).resolve(login))
                    .build(), HttpResponse.BodyHandlers.discarding());
            assertThat(second.statusCode()).isEqualTo(302);
            assertThat(second.headers().firstValue("Location").orElseThrow()).startsWith(ISSUER
                    + "/protocol/openid-connect/auth");
        }
    }
}
