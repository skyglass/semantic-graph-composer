package net.skycomposer.semanticgraph.workspaces;

import java.util.Map;
import java.util.function.Supplier;

import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.api.model.LimitRangeBuilder;
import io.fabric8.kubernetes.api.model.NamespaceBuilder;
import io.fabric8.kubernetes.api.model.Quantity;
import io.fabric8.kubernetes.api.model.ResourceQuotaBuilder;
import io.fabric8.kubernetes.api.model.SecretBuilder;
import io.fabric8.kubernetes.api.model.networking.v1.NetworkPolicyBuilder;
import io.fabric8.kubernetes.api.model.networking.v1.NetworkPolicyPeer;
import io.fabric8.kubernetes.api.model.networking.v1.NetworkPolicyPeerBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * The cluster: one namespace per workspace with its quota, its limit range, its network policy, and the Secret
 * {@code workspace-login} (ADR-26). Each object is created only when it is missing, so a run over a complete workspace
 * changes nothing.
 */
public final class KubernetesCluster implements Cluster {
    /** The Secret of a workspace's namespace that keeps its client. */
    public static final String CLIENT = "workspace-client";
    /** The Secret of an earlier version, which kept a password. */
    public static final String PASSWORD_LOGIN = "workspace-login";
    private static final String NAME = "kubernetes.io/metadata.name";
    private final KubernetesClient client;
    private final String gatewayNamespace;
    private final String ingressNamespace;

    /**
     * @param client           the cluster's client, with the right to manage namespaces
     * @param gatewayNamespace the namespace of the gateway, the only one a workspace reaches besides DNS
     * @param ingressNamespace the namespace of the ingress controller, the only one that reaches a workspace
     */
    public KubernetesCluster(final KubernetesClient client, final String gatewayNamespace,
            final String ingressNamespace) {
        this.client = client;
        this.gatewayNamespace = gatewayNamespace;
        this.ingressNamespace = ingressNamespace;
    }

    @Override
    public void ensureNamespace(final WorkspaceName workspace) {
        if (this.client.namespaces().withName(workspace.namespace()).get() == null) {
            create(workspace, () -> this.client.namespaces().resource(new NamespaceBuilder().withNewMetadata()
                    .withName(workspace.namespace()).addToLabels("semanticgraph.skycomposer.net/workspace",
                            workspace.slug()).endMetadata().build()).create());
        }
    }

    @Override
    public void ensureQuota(final WorkspaceName workspace, final WorkspaceQuota quota) {
        final String namespace = workspace.namespace();
        if (this.client.resourceQuotas().inNamespace(namespace).withName("workspace").get() == null) {
            create(workspace, () -> this.client.resourceQuotas().inNamespace(namespace).resource(
                    new ResourceQuotaBuilder().withNewMetadata().withName("workspace").endMetadata().withNewSpec()
                            .withHard(Map.of("requests.cpu", new Quantity(quota.requestedCpu()), "requests.memory",
                                    new Quantity(quota.requestedMemory()), "limits.cpu", new Quantity(quota.cpuLimit()),
                                    "limits.memory", new Quantity(quota.memoryLimit()), "pods",
                                    new Quantity(String.valueOf(quota.pods()))))
                            .endSpec().build()).create());
        }
        if (this.client.limitRanges().inNamespace(namespace).withName("workspace").get() == null) {
            // A container without its own requests and limits gets these, so the quota admits it.
            create(workspace, () -> this.client.limitRanges().inNamespace(namespace).resource(new LimitRangeBuilder()
                    .withNewMetadata().withName("workspace").endMetadata().withNewSpec().addNewLimit()
                    .withType("Container").withDefaultRequest(Map.of("cpu", new Quantity("100m"), "memory",
                            new Quantity("128Mi"))).withDefault(Map.of("cpu", new Quantity("500m"), "memory",
                                    new Quantity("512Mi"))).endLimit().endSpec().build()).create());
        }
    }

    @Override
    public void ensureNetworkPolicy(final WorkspaceName workspace) {
        final String namespace = workspace.namespace();
        if (this.client.network().v1().networkPolicies().inNamespace(namespace).withName("workspace").get() != null) {
            return;
        }
        final NetworkPolicyPeer dns = new NetworkPolicyPeerBuilder().withNewNamespaceSelector()
                .addToMatchLabels(NAME, "kube-system").endNamespaceSelector().withNewPodSelector()
                .addToMatchLabels("k8s-app", "kube-dns").endPodSelector().build();
        create(workspace, () -> this.client.network().v1().networkPolicies().inNamespace(namespace).resource(
                new NetworkPolicyBuilder().withNewMetadata().withName("workspace").endMetadata().withNewSpec()
                        .withNewPodSelector().endPodSelector().withPolicyTypes("Ingress", "Egress")
                        .addNewIngress().withFrom(namespace(this.ingressNamespace)).endIngress()
                        .addNewEgress().withTo(namespace(this.gatewayNamespace)).endEgress()
                        .addNewEgress().withTo(dns).addNewPort().withProtocol("UDP").withNewPort(53).endPort()
                        .addNewPort().withProtocol("TCP").withNewPort(53).endPort().endEgress()
                        .endSpec().build()).create());
    }

    @Override
    public void keepClient(final WorkspaceName workspace, final WorkspaceClient kept) {
        // Created without reading first: the studio may not read Secrets; an answer 409 means the client is kept.
        createUnlessKept(workspace, () -> this.client.secrets().inNamespace(workspace.namespace()).resource(new SecretBuilder()
                .withNewMetadata().withName(CLIENT).endMetadata().withType("Opaque").withStringData(Map.of(
                        "client-id", kept.clientId(), "client-secret", kept.clientSecret(), "token-endpoint",
                        kept.tokenEndpoint(), "url", kept.gatewayUrl(), "username", kept.role())).build()).create());
    }

    @Override
    public void removePasswordLogin(final WorkspaceName workspace) {
        // Deleted without reading first; a Secret that is gone already is no error.
        try {
            this.client.secrets().inNamespace(workspace.namespace()).withName(PASSWORD_LOGIN).delete();
        } catch (final KubernetesClientException exception) {
            if (exception.getCode() != 404) {
                throw refused(workspace, exception);
            }
        }
    }

    private static NetworkPolicyPeer namespace(final String name) {
        return new NetworkPolicyPeerBuilder().withNewNamespaceSelector().addToMatchLabels(NAME, name)
                .endNamespaceSelector().build();
    }

    private static void create(final WorkspaceName workspace, final Supplier<HasMetadata> create) {
        try {
            create.get();
        } catch (final KubernetesClientException exception) {
            throw refused(workspace, exception);
        }
    }

    private static void createUnlessKept(final WorkspaceName workspace, final Supplier<HasMetadata> create) {
        try {
            create.get();
        } catch (final KubernetesClientException exception) {
            if (exception.getCode() != 409) {
                throw refused(workspace, exception);
            }
        }
    }

    private static SemanticGraphException refused(final WorkspaceName workspace,
            final KubernetesClientException exception) {
        return new SemanticGraphException(ErrorMessage.of("E-SGR-WSP-3", "The cluster refused an object of the "
                + "namespace " + workspace.namespace() + ": " + exception.getMessage(), "Check that the "
                + "provisioner's service account may manage namespaces, quotas, network policies, and secrets, "
                + "then run the provisioner again; it finishes what it started."), exception);
    }
}
