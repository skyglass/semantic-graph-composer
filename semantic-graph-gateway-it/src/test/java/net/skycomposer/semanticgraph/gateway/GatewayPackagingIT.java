package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;

/**
 * Findings about how the gateway is packaged. A new finding is tagged {@code pending} and runs on demand with
 * {@code -Dtest.excludeTags=none -Dgroups=gateway-finding} until the gateway fixes it.
 */
@Tag("gateway-finding")
class GatewayPackagingIT {
    @Test
    @Tag("pending")
    @DisplayName("GF-4, seen on gateway 0.1.2: the gateway's jar ships the library its Keycloak plugin needs")
    void theKeycloakPluginHasItsLibrary() throws IOException {
        try (JarFile gateway = new JarFile(System.getProperty(SemanticGraphExtension.GATEWAY_JAR))) {
            final List<String> libraries = gateway.stream().map(ZipEntry::getName)
                    .filter(name -> name.startsWith("BOOT-INF/lib/")).toList();
            assertThat(libraries).anyMatch(name -> name.startsWith("BOOT-INF/lib/sgc-identity-keycloak-"));
            assertThat(libraries).anyMatch(name -> name.startsWith("BOOT-INF/lib/nimbus-jose-jwt-"));
        }
    }
}
