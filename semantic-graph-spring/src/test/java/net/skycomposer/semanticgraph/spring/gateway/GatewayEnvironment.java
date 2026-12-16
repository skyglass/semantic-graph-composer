package net.skycomposer.semanticgraph.spring.gateway;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import net.skycomposer.sgc.jdbc.SgcDriver;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * A real SQL Gateway Composer in front of PostgreSQL with Apache AGE, started once per test JVM (ADR-16): PostgreSQL
 * from Apache AGE's image of the PostgreSQL version the gateway supports, accepting TLS only with a certificate of the
 * reference project's test certificate authority; the gateway from its own Spring Boot jar, in a JVM of its own, with
 * one instance's directories for its instance group and object storage, so it takes asynchronous writes. A client
 * reaches it with `sgc-jdbc` over the gateway's WebSocket protocol, or with PostgreSQL's driver over the gateway's
 * PostgreSQL protocol, the only one on which the gateway reads the `sgc:` markers. The DBA
 * creates the application's role and schema, the gateway's apply and catalog logins, and its configuration database. Every password
 * is generated for this run and passed to the gateway as a file only its owner reads.
 */
final class GatewayEnvironment implements AutoCloseable {
    /** The reference database the application logs in to. */
    static final String DATABASE = "shop";
    /** The application's schema. */
    static final String SCHEMA = "shop";
    /** The property graph of the semantic model. */
    static final String GRAPH = "shop_graph";
    /** The application's role. */
    static final String APPLICATION = "shop_app";

    private static final String IMAGE = "apache/age:release_PG18_1.8.0";
    private static final String DBA = "dba";
    private static final String APPLY_LOGIN = "sgc_apply";
    private static final String CATALOG_LOGIN = "sgc_catalog";
    private static final String CONFIGURATION_LOGIN = "sgc_config";
    private static final String CONFIGURATION_DATABASE = "sgc_configuration";
    private static final Duration START_TIMEOUT = Duration.ofMinutes(3);
    private static final Path BUILD = Path.of("target", "gateway-it").toAbsolutePath();

    /** TLS only: plain-text connections over the network are refused; the image's own scripts use the socket. */
    private static final String PG_HBA = """
            local all all trust
            hostssl all all all scram-sha-256
            hostnossl all all all reject
            """;
    /** Copies the key to a file of the user postgres, which PostgreSQL requires, then starts as the image does. */
    private static final String ENTRYPOINT = "install -o postgres -g postgres -m 0600 /certs/server.key "
            + "/var/lib/postgresql/server.key && exec docker-entrypoint.sh \"$0\" \"$@\"";

    private final PostgreSQLContainer database;
    private final Process gateway;
    private final int webSocketPort;
    private final int protocolPort;
    private final String applicationPassword;
    private final Path authority;

    private GatewayEnvironment(final PostgreSQLContainer database, final Process gateway, final int webSocketPort,
            final int protocolPort, final String applicationPassword, final Path authority) {
        this.database = database;
        this.gateway = gateway;
        this.webSocketPort = webSocketPort;
        this.protocolPort = protocolPort;
        this.applicationPassword = applicationPassword;
        this.authority = authority;
    }

    /**
     * Starts the environment of this test run on first use, and keeps it in JUnit's root store, which closes it at the
     * end of the run, before the JVM's shutdown hooks stop the containers: the gateway first, then its database.
     */
    static final class Extension implements BeforeAllCallback {
        @Override
        public void beforeAll(final ExtensionContext context) {
            context.getRoot().getStore(ExtensionContext.Namespace.GLOBAL).computeIfAbsent(GatewayEnvironment.class,
                    key -> Holder.ENVIRONMENT, GatewayEnvironment.class);
        }
    }

    /** @return the environment of this test run, started on first use */
    static GatewayEnvironment shared() {
        return Holder.ENVIRONMENT;
    }

    /** @return the application's data source: `sgc-jdbc` to the gateway, with the application's own login */
    DataSource dataSource() {
        return new SimpleDriverDataSource(new SgcDriver(), jdbcUrl(), APPLICATION, this.applicationPassword);
    }

    /** @return the application's `sgc-jdbc` URL, which verifies the gateway's certificate and host */
    String jdbcUrl() {
        return "jdbc:sgc://localhost:" + this.webSocketPort + "/" + DATABASE + "?sslrootcert=" + this.authority;
    }

    /**
     * @return the application's data source through the gateway's PostgreSQL protocol, with PostgreSQL's own driver:
     *         the protocol on which the gateway reads the `sgc:` markers and buffers asynchronous writes
     */
    DataSource postgresqlDataSource() {
        return new SimpleDriverDataSource(new org.postgresql.Driver(), postgresqlUrl(), APPLICATION,
                this.applicationPassword);
    }

    /** @return the URL of the gateway's PostgreSQL protocol, which verifies the gateway's certificate and host */
    String postgresqlUrl() {
        return "jdbc:postgresql://localhost:" + this.protocolPort + "/" + DATABASE + "?sslmode=verify-full&sslrootcert="
                + this.authority + "&channelBinding=disable";
    }

    /** @return the file of the gateway's own log */
    static Path gatewayLog() {
        return BUILD.resolve("gateway.log");
    }

    private static GatewayEnvironment start() {
        try {
            Files.createDirectories(BUILD);
            final TestCertificateAuthority authority = TestCertificateAuthority.shared();
            final String dbaPassword = secret();
            final String applicationPassword = secret();
            final String applyPassword = secret();
            final String configurationPassword = secret();
            final String catalogPassword = secret();
            final PostgreSQLContainer database = new PostgreSQLContainer(
                    DockerImageName.parse(IMAGE).asCompatibleSubstituteFor("postgres"))
                    .withDatabaseName(DATABASE).withUsername(DBA).withPassword(dbaPassword)
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverCertificate()), 0644),
                            "/certs/server.pem")
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverKey()), 0600),
                            "/certs/server.key")
                    .withCopyToContainer(Transferable.of(PG_HBA, 0644), "/certs/pg_hba.conf")
                    .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh", "-c", ENTRYPOINT))
                    .withCommand("postgres", "-c", "fsync=off", "-c", "ssl=on", "-c",
                            "ssl_cert_file=/certs/server.pem", "-c", "ssl_key_file=/var/lib/postgresql/server.key",
                            "-c", "hba_file=/certs/pg_hba.conf", "-c", "shared_preload_libraries=age");
            database.start();
            final int port = database.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT);
            setUp(verifiedUrl(port, DATABASE, authority), dbaPassword, applicationPassword, applyPassword,
                    catalogPassword, configurationPassword);
            final int webSocketPort = freePort();
            final int protocolPort = freePort();
            final Process gateway = startGateway(port, webSocketPort, protocolPort, authority, applyPassword,
                    catalogPassword, configurationPassword);
            final GatewayEnvironment environment = new GatewayEnvironment(database, gateway, webSocketPort,
                    protocolPort, applicationPassword, TestCertificateAuthority.gateways().caCertificate());
            return environment;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** The DBA's setup, by the reference project's user guide ("Set up the database"), plus what Apache AGE needs. */
    private static void setUp(final String url, final String dbaPassword, final String applicationPassword,
            final String applyPassword, final String catalogPassword, final String configurationPassword) {
        try (Connection connection = DriverManager.getConnection(url, DBA, dbaPassword);
                Statement statement = connection.createStatement()) {
            for (final String sql : List.of(
                    "CREATE EXTENSION IF NOT EXISTS age",
                    "CREATE ROLE " + APPLICATION + " LOGIN PASSWORD '" + applicationPassword + "'",
                    "CREATE SCHEMA " + SCHEMA + " AUTHORIZATION " + APPLICATION,
                    // Apache AGE creates a graph's tables with operator classes of ag_catalog, found on the search path.
                    "ALTER ROLE " + APPLICATION + " SET search_path = " + SCHEMA + ", ag_catalog, public",
                    "GRANT CREATE ON DATABASE " + DATABASE + " TO " + APPLICATION,
                    "GRANT USAGE ON SCHEMA ag_catalog TO " + APPLICATION,
                    "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA ag_catalog TO " + APPLICATION,
                    "CREATE ROLE " + APPLY_LOGIN + " LOGIN PASSWORD '" + applyPassword + "'",
                    "GRANT CONNECT ON DATABASE " + DATABASE + " TO " + APPLY_LOGIN,
                    "CREATE SCHEMA " + APPLY_LOGIN + " AUTHORIZATION " + APPLY_LOGIN,
                    "GRANT USAGE ON SCHEMA " + SCHEMA + " TO " + APPLY_LOGIN,
                    "ALTER DEFAULT PRIVILEGES FOR ROLE " + APPLICATION + " IN SCHEMA " + SCHEMA
                            + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + APPLY_LOGIN,
                    "CREATE ROLE " + CATALOG_LOGIN + " LOGIN PASSWORD '" + catalogPassword + "'",
                    "GRANT CONNECT ON DATABASE " + DATABASE + " TO " + CATALOG_LOGIN,
                    "CREATE ROLE " + CONFIGURATION_LOGIN + " LOGIN PASSWORD '" + configurationPassword + "'",
                    "CREATE DATABASE " + CONFIGURATION_DATABASE + " OWNER " + CONFIGURATION_LOGIN)) {
                statement.execute(sql);
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException("The DBA's setup of the test database failed.", exception);
        }
    }

    private static Process startGateway(final int databasePort, final int webSocketPort, final int protocolPort,
            final TestCertificateAuthority authority, final String applyPassword, final String catalogPassword,
            final String configurationPassword) throws IOException {
        final int serverPort = freePort();
        final Map<String, String> properties = new LinkedHashMap<>();
        properties.put("spring.datasource.url", verifiedUrl(databasePort, CONFIGURATION_DATABASE, authority));
        properties.put("spring.datasource.username", CONFIGURATION_LOGIN);
        properties.put("sgc.gateway.configuration-database.password", "file:" + ownerOnly("configuration.password",
                configurationPassword));
        properties.put("server.port", String.valueOf(serverPort));
        properties.put("sgc.gateway.protocol.port", String.valueOf(protocolPort));
        properties.put("sgc.gateway.ws.port", String.valueOf(webSocketPort));
        // The gateway presents a certificate of its own, not the database's (W-SGC-45).
        final TestCertificateAuthority gateways = TestCertificateAuthority.gateways();
        properties.put("sgc.gateway.protocol.keystore", "file:" + ownerOnly("protocol-keystore.base64",
                Base64.getEncoder().encodeToString(Files.readAllBytes(gateways.serverKeystore()))));
        properties.put("sgc.gateway.protocol.keystore-password", "file:" + ownerOnly("protocol-keystore.password",
                gateways.keystorePassword()));
        properties.put("sgc.gateway.protocol.upstream-trust", "file:" + authority.caCertificate());
        properties.put("sgc.gateway.default-reference", DATABASE);
        properties.put("sgc.gateway.references." + DATABASE + ".url", "postgresql://localhost:" + databasePort + "/"
                + DATABASE);
        properties.put("sgc.gateway.references." + DATABASE + ".apply-user", APPLY_LOGIN);
        properties.put("sgc.gateway.references." + DATABASE + ".apply-password", "file:" + ownerOnly(
                "apply.password", applyPassword));
        properties.put("sgc.gateway.references." + DATABASE + ".catalog-user", CATALOG_LOGIN);
        properties.put("sgc.gateway.references." + DATABASE + ".catalog-password", "file:" + ownerOnly(
                "catalog.password", catalogPassword));
        properties.put("sgc.gateway.buffer.apply.schema", APPLY_LOGIN);
        properties.put("sgc.gateway.schema-configurations.refresh-interval", "0s");
        properties.put("sgc.gateway.instance-group.instance-id", "semantic-graph-it");
        properties.put("sgc.gateway.instance-group.directory", ownerOnlyDirectory("instance-group").toString());
        properties.put("sgc.gateway.object-storage.directory", ownerOnlyDirectory("objects").toString());
        final List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--sun-misc-unsafe-memory-access=allow", "-Xmx768m", "-jar", gatewayJar().toString()));
        properties.forEach((name, value) -> command.add("--" + name + "=" + value));
        final Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(gatewayLog().toFile()).start();
        awaitReady(process, serverPort);
        return process;
    }

    private static void awaitReady(final Process process, final int serverPort) {
        final HttpClient http = HttpClient.newHttpClient();
        final URI readiness = URI.create("http://localhost:" + serverPort + "/actuator/health/readiness");
        Awaitility.await("the gateway's readiness, see " + gatewayLog()).atMost(START_TIMEOUT)
                .pollInterval(Duration.ofMillis(500)).ignoreExceptionsInstanceOf(IOException.class).until(() -> {
                    if (!process.isAlive()) {
                        throw new IllegalStateException("The gateway ended with " + process.exitValue() + "; see "
                                + gatewayLog());
                    }
                    return http.send(HttpRequest.newBuilder(readiness).timeout(Duration.ofSeconds(2)).build(),
                            HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
                });
    }

    @Override
    public void close() {
        this.gateway.destroy();
        try {
            if (!this.gateway.waitFor(30, TimeUnit.SECONDS)) {
                this.gateway.destroyForcibly();
            }
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            this.gateway.destroyForcibly();
        }
        this.database.stop();
    }

    private static Path gatewayJar() {
        final String jar = System.getProperty("sgc.gateway.jar");
        if (jar == null || !Files.isRegularFile(Path.of(jar))) {
            throw new IllegalStateException("The gateway's jar is missing: run the integration tests with "
                    + "./mvnw verify -Psql-gateway-composer, which copies it from the local Maven repository.");
        }
        return Path.of(jar);
    }

    private static String verifiedUrl(final int port, final String database, final TestCertificateAuthority authority) {
        return "jdbc:postgresql://localhost:" + port + "/" + database + "?sslmode=verify-full&sslrootcert="
                + authority.caCertificate();
    }

    private static String secret() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static Path ownerOnly(final String name, final String content) throws IOException {
        final Path file = Files.createTempFile(BUILD, name, ".tmp");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        Files.writeString(file, content);
        file.toFile().deleteOnExit();
        return file;
    }

    private static Path ownerOnlyDirectory(final String name) throws IOException {
        final Path directory = Files.createTempDirectory(BUILD, name);
        Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
        return directory;
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static final class Holder {
        private static final GatewayEnvironment ENVIRONMENT = start();
    }
}
