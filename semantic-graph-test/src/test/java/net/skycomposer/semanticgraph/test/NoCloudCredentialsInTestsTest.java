package net.skycomposer.semanticgraph.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Every test JVM runs with empty cloud credential files, instance metadata turned off, and none of the credential
 * variables of the usual cloud SDK lookup (ADR-48). The test reads only the build settings, never the environment of a
 * running JVM, so it never looks at a developer's real credentials.
 */
class NoCloudCredentialsInTestsTest {
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final String EMPTY_FILE = "${maven.multiModuleProjectDirectory}/parent/no-cloud-credentials";
    /** The credential variables of the usual cloud SDK lookup; their names only, never a value. */
    private static final List<String> CREDENTIAL_VARIABLES = List.of("AWS_ACCESS_KEY_ID", "AWS_SECRET_ACCESS_KEY", "AWS_SESSION_TOKEN", "AWS_PROFILE", "AWS_DEFAULT_PROFILE", "AWS_SDK_LOAD_CONFIG", "AWS_WEB_IDENTITY_TOKEN_FILE", "AWS_ROLE_ARN", "AWS_ROLE_SESSION_NAME", "AWS_CONTAINER_CREDENTIALS_FULL_URI", "AWS_CONTAINER_CREDENTIALS_RELATIVE_URI", "AWS_CONTAINER_AUTHORIZATION_TOKEN", "AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE");

    // [utest -> dsn~tests-never-load-cloud-credentials~1]
    @ParameterizedTest
    @ValueSource(strings = {"maven-surefire-plugin", "maven-failsafe-plugin"})
    void everyTestJvmRunsWithoutCloudCredentials(final String plugin) throws Exception {
        final Element configuration = configuration(plugin);

        assertThat(values(configuration, "environmentVariables")).containsAllEntriesOf(Map.of("AWS_CONFIG_FILE",
                EMPTY_FILE, "AWS_SHARED_CREDENTIALS_FILE", EMPTY_FILE, "AWS_EC2_METADATA_DISABLED", "true"));
        assertThat(values(configuration, "excludedEnvironmentVariables").values())
                .containsExactlyInAnyOrderElementsOf(CREDENTIAL_VARIABLES);
        assertThat(values(configuration, "systemPropertyVariables")).containsAllEntriesOf(Map.of("aws.configFile",
                EMPTY_FILE, "aws.sharedCredentialsFile", EMPTY_FILE, "aws.disableEc2Metadata", "true"));
    }

    // [utest -> dsn~tests-never-load-cloud-credentials~1]
    @Test
    void theCredentialFileOfTheTestsIsEmptyAndNoModuleOverridesTheSettings() throws IOException {
        assertThat(ROOT.resolve("parent/no-cloud-credentials")).isEmptyFile();
        final List<Path> overriding = new ArrayList<>();
        try (Stream<Path> files = Files.walk(ROOT)) {
            for (final Path pom : files.filter(file -> file.getFileName().toString().equals("pom.xml"))
                    .filter(file -> !ROOT.relativize(file).toString().contains("target"))
                    .filter(file -> !file.equals(ROOT.resolve("parent/pom.xml"))).toList()) {
                final String text = Files.readString(pom);
                if (Stream.of("<environmentVariables", "<excludedEnvironmentVariables", "combine.self", "aws.",
                        "AWS_").anyMatch(text::contains)) {
                    overriding.add(ROOT.relativize(pom));
                }
            }
        }
        assertThat(overriding).as("modules that change the test JVM's credential settings").isEmpty();
    }

    private static Element configuration(final String plugin) throws Exception {
        final Document parent = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(ROOT.resolve("parent/pom.xml").toFile());
        final NodeList ids = parent.getElementsByTagName("artifactId");
        for (int i = 0; i < ids.getLength(); i++) {
            final Node id = ids.item(i);
            if (plugin.equals(id.getTextContent().strip()) && "plugin".equals(id.getParentNode().getNodeName())) {
                final NodeList children = ((Element) id.getParentNode()).getElementsByTagName("configuration");
                assertThat(children.getLength()).as(plugin + " configuration").isPositive();
                return (Element) children.item(0);
            }
        }
        throw new AssertionError("The parent has no " + plugin + ".");
    }

    private static Map<String, String> values(final Element configuration, final String name) {
        final Map<String, String> values = new LinkedHashMap<>();
        final NodeList found = configuration.getElementsByTagName(name);
        if (found.getLength() > 0) {
            final NodeList children = found.item(0).getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i) instanceof final Element child) {
                    values.put(child.getTagName() + "#" + i, child.getTextContent().strip());
                }
            }
        }
        final Map<String, String> byName = new LinkedHashMap<>();
        values.forEach((key, value) -> byName.put(name.startsWith("excluded") ? key : key.substring(0,
                key.indexOf('#')), value));
        return byName;
    }
}
