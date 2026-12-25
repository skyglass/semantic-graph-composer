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
    /** traefik/whoami v1.11.0, pinned by its digest: the stand-ins of the peers and of a workspace's application. */
    private static final String ECHO = "docker.io/traefik/whoami@sha256:4f90b33ddca9c4d4f06527070d6e503b16d71016edea036842be2a84e60c91cb";
    /** busybox 1.37.0, pinned by its digest: the probes of the allowed traffic. */
    private static final String PROBE = "docker.io/library/busybox@sha256:aa0fa572d0630601cc88d8f42cd617c4703cef2448bef4a1dbfdcd7c64c39e8a";
    private static final String GATEWAY = "gateway.sql-gateway-composer.svc.cluster.local";
    private static final String STUDIO = StudioChart.RELEASE + "." + StudioChart.RELEASE + ".svc.cluster.local";
    private static final String WORKSPACE = "stand-in.ws-gil.svc.cluster.local";
    /** Containers on the test's network, outside k3s: Keycloak's, the database's, and an address nobody allowed. */
    private static GenericContainer<?> keycloak;
    private static GenericContainer<?> database;
    private static GenericContainer<?> outside;
    private static String apiServer;
    private static int apiServerPort;

    @BeforeAll
    @SuppressWarnings("resource")
    static void install() throws IOException, InterruptedException {
        network = Network.newNetwork();
        k3s = new GenericContainer<>(K3S).withPrivilegedMode(true).withNetwork(network).withNetworkAliases("k3s")
                .withTmpFs(Map.of("/run", "", "/var/run", "")).withExposedPorts(6443).withCommand("server",
                        "--disable=metrics-server,servicelb", "--tls-san=k3s", "--tls-san=localhost")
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
        awaitTraefik();
        keycloak = outsideTheCluster("keycloak-stand-in");
        database = outsideTheCluster("database-stand-in");
        outside = outsideTheCluster("outside");
        cluster.load(new java.io.ByteArrayInputStream(GATEWAY_STAND_IN.getBytes(StandardCharsets.UTF_8)))
                .serverSideApply();
        final io.fabric8.kubernetes.api.model.EndpointAddress api = cluster.endpoints().inNamespace("default")
                .withName("kubernetes").get().getSubsets().get(0).getAddresses().get(0);
        apiServer = api.getIp();
        apiServerPort = cluster.endpoints().inNamespace("default").withName("kubernetes").get().getSubsets().get(0)
                .getPorts().get(0).getPort();
        chart = new StudioChart(network, kubeconfig.replace("https://127.0.0.1:6443", "https://k3s:6443"));
        final Map<String, String> values = StudioChart.values();
        values.put("image.repository", IMAGE);
        values.put("keycloak.issuer", ISSUER);
        // In k3s, Traefik runs in kube-system (T4).
        values.put("cluster.ingressNamespace", "kube-system");
        values.keySet().removeIf(name -> name.startsWith("networkPolicy.egress"));
        values.put("networkPolicy.egress[0].to[0].ipBlock.cidr", address(keycloak) + "/32");
        values.put("networkPolicy.egress[0].ports[0].port", "80");
        values.put("networkPolicy.egress[1].to[0].ipBlock.cidr", address(database) + "/32");
        values.put("networkPolicy.egress[1].ports[0].port", "80");
        values.put("networkPolicy.egress[2].to[0].namespaceSelector.matchLabels.kubernetes\\.io/metadata\\.name",
                "sql-gateway-composer");
        values.put("networkPolicy.egress[2].ports[0].port", "80");
        values.put("networkPolicy.apiServer.cidr", apiServer + "/32");
        values.put("networkPolicy.apiServer.port", String.valueOf(apiServerPort));
        values.put("networkPolicy.nodeCidr", apiServer + "/32");
        installed = chart.install(values);
        if (installed.getExitCode() == 0) {
            deployTheStandIn();
            // The workspace's own policy, as the provisioner creates it.
            new net.skycomposer.semanticgraph.workspaces.KubernetesCluster(cluster, "sql-gateway-composer",
                    "kube-system").ensureNetworkPolicy(new net.skycomposer.semanticgraph.workspaces.WorkspaceName(
                            "gil"));
            cluster.namespaces().resource(new NamespaceBuilder().withNewMetadata().withName("ws-hal").endMetadata()
                    .build()).create();
            for (final String namespace : java.util.List.of(StudioChart.RELEASE, "ws-gil", "ws-hal")) {
                cluster.pods().inNamespace(namespace).resource(new io.fabric8.kubernetes.api.model.PodBuilder()
                        .withNewMetadata().withName("probe").endMetadata().withNewSpec().addNewContainer()
                        .withName("probe").withImage(PROBE).withCommand("sleep", "3600").endContainer().endSpec()
                        .build()).create();
            }
            for (final String namespace : java.util.List.of(StudioChart.RELEASE, "ws-gil", "ws-hal")) {
                cluster.pods().inNamespace(namespace).withName("probe").waitUntilReady(3,
                        java.util.concurrent.TimeUnit.MINUTES);
            }
        }
    }

    /** A stand-in on the test's network, outside the cluster, answering HTTP on port 80. */
    @SuppressWarnings("resource")
    private static GenericContainer<?> outsideTheCluster(final String alias) {
        final GenericContainer<?> container = new GenericContainer<>(DockerImageName.parse(ECHO)).withNetwork(network)
                .withNetworkAliases(alias).withExposedPorts(80);
        container.start();
        return container;
    }

    private static String address(final GenericContainer<?> container) {
        return container.getContainerInfo().getNetworkSettings().getNetworks().values().iterator().next()
                .getIpAddress();
    }

    private static final String GATEWAY_STAND_IN = """
            apiVersion: v1
            kind: Namespace
            metadata:
              name: sql-gateway-composer
            ---
            apiVersion: apps/v1
            kind: Deployment
            metadata:
              name: gateway
              namespace: sql-gateway-composer
            spec:
              selector:
                matchLabels: {app: gateway}
              template:
                metadata:
                  labels: {app: gateway}
                spec:
                  containers:
                    - name: echo
                      image: docker.io/traefik/whoami@sha256:4f90b33ddca9c4d4f06527070d6e503b16d71016edea036842be2a84e60c91cb
                      ports: [{containerPort: 80}]
            ---
            apiVersion: v1
            kind: Service
            metadata:
              name: gateway
              namespace: sql-gateway-composer
            spec:
              selector: {app: gateway}
              ports: [{port: 80, targetPort: 80}]
            """;

    /**
     * @return whether a TCP connection from the probe of the namespace to the host and port succeeds, once the
     *         network policy controller agrees: asked again until it answers as expected or a minute passed
     */
    private static boolean connects(final String namespace, final String host, final int port, final boolean expected)
            throws InterruptedException {
        return settles(expected, () -> probe(namespace, "nc", "-z", "-w", "3", host, String.valueOf(port)) == 0);
    }

    private static boolean settles(final boolean expected, final java.util.function.BooleanSupplier check)
            throws InterruptedException {
        final long deadline = System.nanoTime() + Duration.ofMinutes(1).toNanos();
        boolean answer = check.getAsBoolean();
        while (answer != expected && System.nanoTime() < deadline) {
            Thread.sleep(2000);
            answer = check.getAsBoolean();
        }
        return answer;
    }

    private static int probe(final String namespace, final String... command) {
        final java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        try (io.fabric8.kubernetes.client.dsl.ExecWatch watch = cluster.pods().inNamespace(namespace).withName("probe")
                .writingOutput(output).writingError(output).exec(command)) {
            return watch.exitCode().get(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (final java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException failed) {
            return -1;
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    /** k3s installs Traefik with its CRDs a while after the node is ready. */
    private static void awaitTraefik() throws InterruptedException {
        final long deadline = System.nanoTime() + Duration.ofMinutes(4).toNanos();
        while (cluster.apiextensions().v1().customResourceDefinitions().withName("middlewares.traefik.io").get() == null
                || cluster.pods().inNamespace("kube-system").withLabel("app.kubernetes.io/name", "traefik").list()
                        .getItems().stream().noneMatch(pod -> pod.getStatus().getConditions().stream().anyMatch(
                                condition -> condition.getType().equals("Ready") && condition.getStatus().equals(
                                        "True")))) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("Traefik did not become ready in k3s");
            }
            Thread.sleep(2000);
        }
    }

    /** An echo application at the workspace's address, until a workspace's own application is deployed. */
    private static void deployTheStandIn() {
        cluster.load(new java.io.ByteArrayInputStream(STAND_IN.getBytes(StandardCharsets.UTF_8))).serverSideApply();
        cluster.apps().deployments().inNamespace("ws-gil").withName("stand-in").waitUntilReady(3,
                java.util.concurrent.TimeUnit.MINUTES);
    }

    private static final String STAND_IN = """
            apiVersion: v1
            kind: Namespace
            metadata:
              name: ws-gil
              labels:
                semanticgraph.skycomposer.net/workspace: gil
            ---
            apiVersion: apps/v1
            kind: Deployment
            metadata:
              name: stand-in
              namespace: ws-gil
            spec:
              selector:
                matchLabels: {app: stand-in}
              template:
                metadata:
                  labels: {app: stand-in}
                spec:
                  containers:
                    - name: echo
                      # traefik/whoami v1.11.0, pinned by its digest: it answers with the headers it received.
                      image: docker.io/traefik/whoami@sha256:4f90b33ddca9c4d4f06527070d6e503b16d71016edea036842be2a84e60c91cb
                      ports: [{containerPort: 80}]
            ---
            apiVersion: v1
            kind: Service
            metadata:
              name: stand-in
              namespace: ws-gil
            spec:
              selector: {app: stand-in}
              ports: [{port: 80, targetPort: 80}]
            ---
            apiVersion: networking.k8s.io/v1
            kind: Ingress
            metadata:
              name: stand-in
              namespace: ws-gil
              annotations:
                traefik.ingress.kubernetes.io/router.middlewares: workspace-studio-workspace-studio-gate@kubernetescrd
            spec:
              rules:
                - host: gil.apps.studio.example
                  http:
                    paths:
                      - path: /
                        pathType: Prefix
                        backend:
                          service: {name: stand-in, port: {number: 80}}
            ---
            # The same application without the gate, to show that the ingress controller reaches it.
            apiVersion: networking.k8s.io/v1
            kind: Ingress
            metadata:
              name: open
              namespace: ws-gil
            spec:
              rules:
                - host: open.apps.studio.example
                  http:
                    paths:
                      - path: /
                        pathType: Prefix
                        backend:
                          service: {name: stand-in, port: {number: 80}}
            """;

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
        for (final GenericContainer<?> standIn : new GenericContainer<?>[] {keycloak, database, outside}) {
            if (standIn != null) {
                standIn.stop();
            }
        }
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
    void theWorkspacesAddressSendsABrowserToTheLoginAndRefusesAnyOtherClient() throws IOException,
            InterruptedException {
        assertThat(installed.getExitCode()).isZero();
        final io.fabric8.kubernetes.api.model.Pod traefik = cluster.pods().inNamespace("kube-system").withLabel(
                "app.kubernetes.io/name", "traefik").list().getItems().get(0);
        try (LocalPortForward web = cluster.pods().inNamespace("kube-system").withName(traefik.getMetadata()
                .getName()).portForward(8000)) {
            String browser = "";
            final long deadline = System.nanoTime() + Duration.ofMinutes(2).toNanos();
            while (System.nanoTime() < deadline) {
                browser = request(web.getLocalPort(), "text/html");
                if (!browser.startsWith("HTTP/1.1 404")) {
                    break;
                }
                Thread.sleep(2000);
            }
            // The gate's answer shows that Traefik reaches the studio through the studio's network policy (T3).
            assertThat(browser).startsWith("HTTP/1.1 302").containsIgnoringCase(
                    "Location: http://studio.example/address-login?host=gil.apps.studio.example").doesNotContain(
                            "Hostname:");
            assertThat(request(web.getLocalPort(), "application/json")).startsWith("HTTP/1.1 401").doesNotContain(
                    "Hostname:");
        }
    }

    /** A request to the workspace's address through Traefik, by its host name, as a browser or another client. */
    private static String request(final int port, final String accept) throws IOException {
        return request(port, "gil.apps.studio.example", accept);
    }

    private static String request(final int port, final String host, final String accept) throws IOException {
        try (java.net.Socket socket = new java.net.Socket("localhost", port)) {
            socket.getOutputStream().write(("GET /orders HTTP/1.1\r\nHost: " + host + "\r\nAccept: "
                    + accept + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theAdminUiSendsARequestWithoutALoginToKeycloak() throws IOException, InterruptedException {
        assertThat(installed.getExitCode()).isZero();
        final HttpClient browser = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        try (LocalPortForward studio = cluster.services().inNamespace(StudioChart.RELEASE).withName(
                StudioChart.RELEASE).portForward(8080)) {
            // A service's port forward reaches the pod's own port, not the service's port 80: the studio's 8080.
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

    // [at -> scn~workspaces.workspace-isolator-keep-the-studio-to-its-allowed-traffic~1]
    @Test
    void theStudioReachesItsPeersAndTheApiServerAndNothingOutsideTheCluster() throws InterruptedException {
        assertThat(installed.getExitCode()).isZero();
        final String studio = StudioChart.RELEASE;
        assertThat(connects("ws-hal", address(outside), 80, true)).as("the outside address answers without a policy")
                .isTrue();
        assertThat(connects(studio, address(keycloak), 80, true)).as("Keycloak").isTrue();
        assertThat(connects(studio, address(database), 80, true)).as("the database").isTrue();
        assertThat(connects(studio, GATEWAY, 80, true)).as("the gateway").isTrue();
        assertThat(connects(studio, apiServer, apiServerPort, true)).as("the cluster's API").isTrue();
        assertThat(connects(studio, address(outside), 80, false)).as("an address outside the cluster").isFalse();
    }

    // [at -> scn~workspaces.workspace-isolator-keep-a-workspace-to-the-gateway-and-dns~1]
    @Test
    void aWorkspaceReachesTheGatewayAndDnsOnly() throws InterruptedException {
        assertThat(installed.getExitCode()).isZero();
        assertThat(settles(true, () -> probe("ws-gil", "nslookup", "kubernetes.default.svc.cluster.local") == 0))
                .as("DNS").isTrue();
        assertThat(connects("ws-gil", GATEWAY, 80, true)).as("the gateway").isTrue();
        assertThat(connects("ws-gil", address(outside), 80, false)).as("an address outside the cluster").isFalse();
        assertThat(connects("ws-gil", STUDIO, 80, false)).as("the studio").isFalse();
        assertThat(connects("ws-gil", apiServer, apiServerPort, false)).as("the cluster's API").isFalse();
    }

    // [at -> scn~workspaces.workspace-isolator-let-only-the-ingress-controller-reach-a-workspace-and-the-studio~1]
    @Test
    void onlyTheIngressControllerReachesAWorkspaceAndTheStudio() throws IOException, InterruptedException {
        assertThat(installed.getExitCode()).isZero();
        assertThat(connects("ws-hal", WORKSPACE, 80, false)).as("another namespace to the workspace").isFalse();
        assertThat(connects("ws-hal", STUDIO, 80, false)).as("another namespace to the studio").isFalse();
        final io.fabric8.kubernetes.api.model.Pod traefik = cluster.pods().inNamespace("kube-system").withLabel(
                "app.kubernetes.io/name", "traefik").list().getItems().get(0);
        try (LocalPortForward web = cluster.pods().inNamespace("kube-system").withName(traefik.getMetadata()
                .getName()).portForward(8000)) {
            String open = "";
            final long deadline = System.nanoTime() + Duration.ofMinutes(2).toNanos();
            while (System.nanoTime() < deadline) {
                open = request(web.getLocalPort(), "open.apps.studio.example", "application/json");
                if (open.startsWith("HTTP/1.1 200")) {
                    break;
                }
                Thread.sleep(2000);
            }
            assertThat(open).as("Traefik to the workspace's application").startsWith("HTTP/1.1 200").contains(
                    "Hostname:");
        }
    }
}
