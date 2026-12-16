package net.skycomposer.semanticgraph.gateway;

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
import java.sql.ResultSet;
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
import org.testcontainers.utility.TestcontainersConfiguration;

import net.skycomposer.sgc.jdbc.SgcDriver;
import net.skycomposer.sgc.testsupport.BuildLock;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * A real SQL Gateway Composer in front of PostgreSQL with Apache AGE, started once per test JVM (ADR-16, ADR-32): PostgreSQL
 * from Apache AGE's image of the PostgreSQL version the gateway supports, accepting TLS only with a certificate of the
 * reference project's test certificate authority; the gateway from its own Spring Boot jar, in a JVM of its own, with
 * one instance's directories for its instance group and object storage, so it takes asynchronous writes. The database
 * container is reused between runs when Testcontainers reuse is enabled ({@code testcontainers.reuse.enable=true} in
 * {@code ~/.testcontainers.properties}), and purged at the start of each run; every test class works in a schema and
 * role of its own ({@link #isolated(String)}), so tests isolate by data, not by restarts. A client
 * reaches it with `sgc-jdbc` over the gateway's WebSocket protocol, or with PostgreSQL's driver over the gateway's
 * PostgreSQL protocol, the only one on which the gateway reads the `sgc:` markers. The DBA
 * creates the gateway's apply and catalog logins and its configuration database, and each test's role and schema. Every
 * password a test or the gateway logs in with is generated for this run and passed to the gateway as a file only its
 * owner reads; only the container's own superuser keeps Testcontainers' default, which a reused container needs, as in
 * the reference project.
 */
public final class GatewayEnvironment implements AutoCloseable {
    /** The reference database the tests log in to. */
    static final String DATABASE = "semantic_graph";

    private static final String IMAGE = "apache/age:release_PG18_1.8.0";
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
    private final String dbaUrl;
    private final String applyLogin;
    private final Path authority;

    private GatewayEnvironment(final PostgreSQLContainer database, final Process gateway, final int webSocketPort,
            final int protocolPort, final String dbaUrl, final Path authority) {
        this.database = database;
        this.gateway = gateway;
        this.webSocketPort = webSocketPort;
        this.protocolPort = protocolPort;
        this.dbaUrl = dbaUrl;
        this.applyLogin = APPLY_LOGIN;
        this.authority = authority;
    }

    /**
     * Starts the environment of this test run on first use, and keeps it in JUnit's root store, which closes it at the
     * end of the run, before the JVM's shutdown hooks stop the containers: the gateway first, then its database.
     */
    public static final class Extension implements BeforeAllCallback {
        @Override
        public void beforeAll(final ExtensionContext context) {
            context.getRoot().getStore(ExtensionContext.Namespace.GLOBAL).computeIfAbsent(GatewayEnvironment.class,
                    key -> shared(), GatewayEnvironment.class);
        }
    }

    /**
     * @return the environment of this test run, started on first use, and started again after JUnit's tests closed it,
     *         for the Cucumber scenarios that run after them
     */
    public static synchronized GatewayEnvironment shared() {
        if (current == null || current.closed) {
            current = start();
        }
        return current;
    }

    private static GatewayEnvironment current;
    private volatile boolean closed;

    /**
     * Creates a schema and a role of their own for a test class, by the DBA, as an application's DBA does: the role owns
     * the schema, may create Apache AGE graphs, and lets the gateway's apply login write its tables.
     *
     * @param name the prefix of the schema's and the role's name, such as {@code shop}
     * @return the schema and the role, with a password generated for this run
     */
    public TestSchema isolated(final String name) {
        final String schema = name + "_" + secret().substring(0, 8);
        final String password = secret();
        try (Connection connection = DriverManager.getConnection(this.dbaUrl, this.database.getUsername(),
                this.database.getPassword()); Statement statement = connection.createStatement()) {
            for (final String sql : List.of(
                    "CREATE ROLE " + schema + " LOGIN PASSWORD '" + password + "'",
                    "CREATE SCHEMA " + schema + " AUTHORIZATION " + schema,
                    // Apache AGE creates a graph's tables with operator classes of ag_catalog, found on the search path.
                    "ALTER ROLE " + schema + " SET search_path = " + schema + ", ag_catalog, public",
                    "GRANT CREATE ON DATABASE " + DATABASE + " TO " + schema,
                    "GRANT USAGE ON SCHEMA ag_catalog TO " + schema,
                    "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA ag_catalog TO " + schema,
                    "GRANT USAGE ON SCHEMA " + schema + " TO " + this.applyLogin,
                    "ALTER DEFAULT PRIVILEGES FOR ROLE " + schema + " IN SCHEMA " + schema
                            + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + this.applyLogin)) {
                statement.execute(sql);
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException("The DBA cannot create the schema " + schema + ".", exception);
        }
        return new TestSchema(this, schema, password);
    }

    /**
     * A schema and its owner role of one test class.
     *
     * @param environment the environment
     * @param schema      the schema's name, also the role's
     * @param password    the role's password, generated for this run
     */
    public record TestSchema(GatewayEnvironment environment, String schema, String password) {
        /** @return the role's data source: `sgc-jdbc` to the gateway's WebSocket protocol */
        public DataSource dataSource() {
            return new SimpleDriverDataSource(new SgcDriver(), this.environment.jdbcUrl(), this.schema, this.password);
        }

        /**
         * @return the role's data source through the gateway's PostgreSQL protocol, with PostgreSQL's own driver: the
         *         protocol on which the gateway reads the `sgc:` markers and buffers asynchronous writes
         */
        public DataSource postgresqlDataSource() {
            return new SimpleDriverDataSource(new org.postgresql.Driver(), this.environment.postgresqlUrl(),
                    this.schema, this.password);
        }

        /** @return the name of the schema's property graph */
        public String graph() {
            return this.schema + "_graph";
        }

        /** @return the role's `sgc-jdbc` URL */
        public String jdbcUrl() {
            return this.environment.jdbcUrl();
        }

        /** @return the URL of the gateway's PostgreSQL protocol */
        public String postgresqlUrl() {
            return this.environment.postgresqlUrl();
        }

        @Override
        public String toString() {
            return "TestSchema[" + this.schema + "]";
        }
    }

    /** @return the `sgc-jdbc` URL of the gateway, which verifies the gateway's certificate and host */
    String jdbcUrl() {
        return "jdbc:sgc://localhost:" + this.webSocketPort + "/" + DATABASE + "?sslrootcert=" + this.authority;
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
            final String applyPassword = secret();
            final String configurationPassword = secret();
            final String catalogPassword = secret();
            final PostgreSQLContainer database = new PostgreSQLContainer(
                    DockerImageName.parse(IMAGE).asCompatibleSubstituteFor("postgres"))
                    .withDatabaseName(DATABASE)
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverCertificate()), 0644),
                            "/certs/server.pem")
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverKey()), 0600),
                            "/certs/server.key")
                    .withCopyToContainer(Transferable.of(PG_HBA, 0644), "/certs/pg_hba.conf")
                    .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh", "-c", ENTRYPOINT))
                    .withCommand("postgres", "-c", "fsync=off", "-c", "ssl=on", "-c",
                            "ssl_cert_file=/certs/server.pem", "-c", "ssl_key_file=/var/lib/postgresql/server.key",
                            "-c", "hba_file=/certs/pg_hba.conf", "-c", "shared_preload_libraries=age")
                    .withLabel("net.skycomposer.semanticgraph.gateway-it", "true")
                    // Asked only where reuse is enabled, so a run without it is not warned.
                    .withReuse(TestcontainersConfiguration.getInstance().environmentSupportsReuse());
            BuildLock.whileHolding(Path.of(System.getProperty("java.io.tmpdir"), "semantic-graph-gateway-it.lock"),
                    database::start);
            final int port = database.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT);
            final String dbaUrl = verifiedUrl(port, DATABASE, authority);
            purge(dbaUrl, database.getUsername(), database.getPassword());
            setUp(dbaUrl, database.getUsername(), database.getPassword(), applyPassword, catalogPassword,
                    configurationPassword);
            final int webSocketPort = freePort();
            final int protocolPort = freePort();
            final Process gateway = startGateway(port, webSocketPort, protocolPort, authority, applyPassword,
                    catalogPassword, configurationPassword);
            final GatewayEnvironment environment = new GatewayEnvironment(database, gateway, webSocketPort,
                    protocolPort, dbaUrl, TestCertificateAuthority.gateways().caCertificate());
            return environment;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * Drops what an earlier run left in a reused container: every graph, every schema but PostgreSQL's, Apache AGE's,
     * and {@code public}, the gateway's configuration database, and every role but the superuser and PostgreSQL's.
     */
    private static void purge(final String url, final String user, final String password) {
        try (Connection connection = DriverManager.getConnection(url, user, password);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE EXTENSION IF NOT EXISTS age");
            for (final String graph : names(statement, "SELECT name FROM ag_catalog.ag_graph")) {
                statement.execute("SELECT ag_catalog.drop_graph('" + graph + "', true)");
            }
            for (final String schema : names(statement, "SELECT nspname FROM pg_namespace WHERE nspname NOT LIKE "
                    + "'pg\\_%' AND nspname NOT IN ('public', 'information_schema', 'ag_catalog')")) {
                statement.execute("DROP SCHEMA \"" + schema + "\" CASCADE");
            }
            statement.execute("DROP DATABASE IF EXISTS " + CONFIGURATION_DATABASE + " WITH (FORCE)");
            for (final String role : names(statement, "SELECT rolname FROM pg_roles WHERE rolname NOT LIKE 'pg\\_%' "
                    + "AND rolname <> current_user")) {
                statement.execute("DROP OWNED BY \"" + role + "\" CASCADE");
                statement.execute("DROP ROLE \"" + role + "\"");
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException("The reused test database cannot be purged.", exception);
        }
    }

    private static List<String> names(final Statement statement, final String query) throws SQLException {
        final List<String> names = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(query)) {
            while (rows.next()) {
                names.add(rows.getString(1));
            }
        }
        return names;
    }

    /** The DBA's setup of the gateway, by the reference project's user guide ("Set up the database"). */
    private static void setUp(final String url, final String user, final String password, final String applyPassword,
            final String catalogPassword, final String configurationPassword) {
        try (Connection connection = DriverManager.getConnection(url, user, password);
                Statement statement = connection.createStatement()) {
            for (final String sql : List.of(
                    "CREATE ROLE " + APPLY_LOGIN + " LOGIN PASSWORD '" + applyPassword + "'",
                    "GRANT CONNECT ON DATABASE " + DATABASE + " TO " + APPLY_LOGIN,
                    "CREATE SCHEMA " + APPLY_LOGIN + " AUTHORIZATION " + APPLY_LOGIN,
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
        this.closed = true;
        this.gateway.destroy();
        try {
            if (!this.gateway.waitFor(30, TimeUnit.SECONDS)) {
                this.gateway.destroyForcibly();
            }
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            this.gateway.destroyForcibly();
        }
        // The database container is never stopped here: a reused one serves the next run, and Testcontainers removes
        // any other at the end of the JVM.
    }

    private static Path gatewayJar() {
        final String jar = System.getProperty("sgc.gateway.jar");
        if (jar == null || !Files.isRegularFile(Path.of(jar))) {
            throw new IllegalStateException("The gateway's jar is missing: build the pinned gateway with "
                    + "scripts/build-pinned-gateway.sh, then run ./mvnw verify -Psql-gateway-composer, which copies it "
                    + "from the local Maven repository.");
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
}
