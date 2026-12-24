package net.skycomposer.semanticgraph.gateway.workspaces;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;

/**
 * A local cluster for the workspace provisioner's scenarios: k3s's control plane alone, in a container. It has no node,
 * so no pod runs; a full k3s node needs the cpuset cgroup, which rootless Podman does not delegate (GH-73). The
 * provisioner only creates objects, which the control plane keeps and validates.
 */
final class LocalCluster implements AutoCloseable {
    private static final DockerImageName K3S = DockerImageName.parse("docker.io/rancher/k3s:v1.31.4-k3s1");
    private static final int API = 6443;
    private final GenericContainer<?> container;
    private final Config config;
    private final KubernetesClient client;

    @SuppressWarnings("resource")
    LocalCluster() {
        this.container = new GenericContainer<>(K3S).withPrivilegedMode(true).withExposedPorts(API).withCommand(
                "server", "--disable-agent", "--disable=traefik,metrics-server,servicelb,local-storage,coredns",
                "--tls-san=localhost");
        this.container.start();
        this.config = Config.fromKubeconfig(kubeconfig());
        this.client = new KubernetesClientBuilder().withConfig(this.config).build();
        awaitReady();
    }

    /** @return the cluster's client, as its administrator */
    KubernetesClient client() {
        return this.client;
    }

    /**
     * @param namespace      the service account's namespace
     * @param serviceAccount its name
     * @return a client of the cluster that acts as the service account, with only the rights bound to it
     */
    KubernetesClient as(final String namespace, final String serviceAccount) {
        final Config impersonating = Config.fromKubeconfig(kubeconfig());
        impersonating.setImpersonateUsername("system:serviceaccount:" + namespace + ":" + serviceAccount);
        impersonating.setImpersonateGroups("system:serviceaccounts", "system:serviceaccounts:" + namespace,
                "system:authenticated");
        return new KubernetesClientBuilder().withConfig(impersonating).build();
    }

    private String kubeconfig() {
        final Instant deadline = Instant.now().plus(Duration.ofSeconds(90));
        while (true) {
            try {
                final String config = this.container.copyFileFromContainer("/etc/rancher/k3s/k3s.yaml",
                        stream -> new String(stream.readAllBytes(), StandardCharsets.UTF_8));
                return config.replace("https://127.0.0.1:" + API, "https://localhost:" + this.container.getMappedPort(
                        API));
            } catch (final RuntimeException notYetWritten) {
                pauseUntil(deadline, notYetWritten);
            }
        }
    }

    private void awaitReady() {
        final Instant deadline = Instant.now().plus(Duration.ofSeconds(90));
        while (true) {
            try {
                if ("ok".equals(this.client.raw("/readyz")) && this.client.namespaces().withName("kube-system")
                        .get() != null) {
                    return;
                }
                pauseUntil(deadline, new IllegalStateException("The local cluster is not ready."));
            } catch (final RuntimeException notYetReady) {
                pauseUntil(deadline, notYetReady);
            }
        }
    }

    private static void pauseUntil(final Instant deadline, final RuntimeException cause) {
        if (Instant.now().isAfter(deadline)) {
            throw new IllegalStateException("The local cluster did not start within 90 s.", cause);
        }
        try {
            Thread.sleep(500);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    @Override
    public void close() {
        this.client.close();
        this.container.stop();
    }
}
