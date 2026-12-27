package net.skycomposer.semanticgraph.test.gateway;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.awaitility.Awaitility;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.TestcontainersConfiguration;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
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
 * the reference project. Test classes lease the environment ({@link #acquire(Path, String)}, {@link #release()}), usually
 * through {@link SemanticGraphTest}; the gateway stays until the JVM ends. Every start of a gateway writes a log of its own,
 * {@code target/semantic-graph-gateway/gateway-<n>-<owner>.log} ({@link #log()}), which a failing test names.
 */
public final class GatewayEnvironment {
    /** The reference database the tests log in to. */
    static final String DATABASE = "semantic_graph";

    private static final String IMAGE = "apache/age:release_PG18_1.8.0";
    private static final String APPLY_LOGIN = "sgc_apply";
    private static final String CATALOG_LOGIN = "sgc_catalog";
    private static final String CONFIGURATION_LOGIN = "sgc_config";
    private static final String CONFIGURATION_DATABASE = "sgc_configuration";
    private static final Duration START_TIMEOUT = Duration.ofMinutes(3);
    private static final Path BUILD = Path.of("target", "semantic-graph-gateway").toAbsolutePath();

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
    private final Path log;
    private TokenLogins tokens;

    private GatewayEnvironment(final PostgreSQLContainer database, final Process gateway, final int webSocketPort,
            final int protocolPort, final String dbaUrl, final Path authority, final Path log) {
        this.database = database;
        this.gateway = gateway;
        this.webSocketPort = webSocketPort;
        this.protocolPort = protocolPort;
        this.dbaUrl = dbaUrl;
        this.applyLogin = APPLY_LOGIN;
        this.authority = authority;
        this.log = log;
    }

    /** The one gateway of this test JVM, kept until the JVM ends. */
    private static final GatewayLease<GatewayEnvironment> LEASE = new GatewayLease<>(GatewayEnvironment::stop,
            GatewayEnvironment::stopAtOnce, Boolean.getBoolean("semanticgraph.gateway.stop-after-last-lease"),
            stop -> Runtime.getRuntime().addShutdownHook(new Thread(stop, "semantic-graph-gateway-stop")));
    /** How many gateways this test JVM started, which numbers their logs. */
    private static int starts;
    /** The log of the gateway started last. */
    private static Path lastLog = BUILD.resolve("gateway.log");
    /** The number of log lines a gateway that ended before it was ready shows in its failure. */
    static final int LAST_LINES = 40;
    private static final Pattern PORT_TAKEN = Pattern.compile(
            "(?i)address already in use|port \\d+ (was )?already in use|BindException");

    /**
     * Leases the environment of this test JVM, and starts it on the first lease, owned by the class that calls.
     *
     * @param gatewayJar the gateway's jar, checked by {@link #gatewayJar(String)}
     * @return the environment
     */
    public static synchronized GatewayEnvironment acquire(final Path gatewayJar) {
        return acquire(gatewayJar, StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(
                frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                        .filter(type -> type != GatewayEnvironment.class).findFirst())
                .map(Class::getSimpleName).orElse("test"));
    }

    /**
     * Leases the environment of this test JVM, and starts it on the first lease; its log is
     * {@code gateway-<n>-<owner>.log}, the n-th start of this JVM, named after the lease that started it.
     *
     * @param gatewayJar the gateway's jar, checked by {@link #gatewayJar(String)}
     * @param owner      the name of the test class that leases it, such as {@code RepositoryThroughTheGatewaySteps}
     * @return the environment
     */
    // [impl -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    public static synchronized GatewayEnvironment acquire(final Path gatewayJar, final String owner) {
        return acquire(gatewayJar, owner, null);
    }

    /**
     * Leases the environment of this test JVM with token logins, and starts it on the first lease. A JVM whose gateway
     * started without them cannot switch: run such tests in a Failsafe execution of their own.
     *
     * @param gatewayJar the gateway's jar
     * @param owner      the name of the test class that leases it
     * @param tokens     the token logins, or null for none
     * @return the environment
     */
    public static synchronized GatewayEnvironment acquire(final Path gatewayJar, final String owner,
            final TokenLogins tokens) {
        final GatewayEnvironment current = LEASE.current();
        if (current != null && !java.util.Objects.equals(current.tokens, tokens)) {
            throw new IllegalStateException("The gateway of this test JVM started " + (current.tokens == null
                    ? "without token logins" : "with other token logins") + "; run " + owner + " in a Failsafe "
                    + "execution of its own.");
        }
        return LEASE.acquire(() -> {
            final GatewayEnvironment started = start(gatewayJar, tokens, BUILD.resolve("gateway-" + ++starts + "-"
                    + owner.replaceAll("[^A-Za-z0-9_-]", "_") + ".log"));
            lastLog = started.log;
            return started;
        });
    }

    /** @return the file of the log of this environment's gateway, which a failing test names */
    public Path log() {
        return this.log;
    }

    /**
     * Ends a lease. The gateway stays until the JVM ends, so the next test class reuses it, unless the run asks for a
     * gateway per lease ({@code semanticgraph.gateway.stop-after-last-lease=true}); the database container is never
     * stopped, since a later run may reuse it.
     */
    public static synchronized void release() {
        LEASE.release();
    }

    /**
     * @param name the path of the gateway's jar, from {@code sgc.gateway.jar}; {@code null} when it is not set
     * @return the jar
     * @throws SemanticGraphException E-SGR-TEST-1 when no jar is named, or the named file does not exist
     */
    // [impl -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    public static Path gatewayJar(final String name) {
        if (name == null || name.isBlank() || !Files.isRegularFile(Path.of(name))) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-TEST-1", "No jar of SQL Gateway Composer for "
                    + "@SemanticGraphTest: " + (name == null || name.isBlank() ? "sgc.gateway.jar is not set."
                            : "sgc.gateway.jar names '" + name + "', which is no file."),
                    "Build the pinned gateway with scripts/build-pinned-gateway.sh, and name its jar (sgc-gateway of "
                            + "the local Maven repository) in the system property or JUnit configuration parameter "
                            + "sgc.gateway.jar, as the profile sql-gateway-composer does."));
        }
        return Path.of(name);
    }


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
                            + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + this.applyLogin,
                    // The repository reads the dead letters of its asynchronous saves (E-SGR-SPR-7); a test role
                    // sees every schema's, which production narrows (note for SQL Gateway Composer).
                    "GRANT USAGE ON SCHEMA " + this.applyLogin + " TO " + schema,
                    "GRANT SELECT ON ALL TABLES IN SCHEMA " + this.applyLogin + " TO " + schema,
                    "ALTER DEFAULT PRIVILEGES FOR ROLE " + this.applyLogin + " IN SCHEMA " + this.applyLogin
                            + " GRANT SELECT ON TABLES TO " + schema)) {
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
            return new DriverDataSource(new SgcDriver(), this.environment.jdbcUrl(), this.schema, this.password);
        }

        /**
         * @return the role's data source through the gateway's PostgreSQL protocol, with PostgreSQL's own driver: the
         *         protocol on which the gateway reads the `sgc:` markers and buffers asynchronous writes
         */
        public DataSource postgresqlDataSource() {
            return new DriverDataSource(new org.postgresql.Driver(), this.environment.postgresqlUrl(), this.schema,
                    this.password);
        }

        /**
         * @return the role's data source straight to the database behind the gateway, with PostgreSQL's own driver: the
         *         direct connection, which bypasses the gateway (ADR-53)
         */
        public DataSource databaseDataSource() {
            return new DriverDataSource(new org.postgresql.Driver(), this.environment.dbaUrl, this.schema,
                    this.password);
        }

        /** @return the URL of the database behind the gateway, for PostgreSQL's own driver: the direct connection */
        public String databaseUrl() {
            return this.environment.dbaUrl;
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

    /**
     * @return the database behind the gateway as its administrator, PostgreSQL directly: for a test that provisions
     *         roles and schemas as the database administrator does (ADR-27)
     */
    public DataSource administrator() {
        return new DriverDataSource(new org.postgresql.Driver(), this.dbaUrl, this.database.getUsername(),
                this.database.getPassword());
    }

    /**
     * @param database another database of the same PostgreSQL server, which the administrator created
     * @return it as its administrator, PostgreSQL directly: for a test of a database the gateway does not serve
     */
    public DataSource administrator(final String database) {
        return new DriverDataSource(new org.postgresql.Driver(), this.dbaUrl.replaceFirst("/" + DATABASE + "(?=\\?|$)",
                "/" + database), this.database.getUsername(), this.database.getPassword());
    }

    /** @return the gateway's login that applies asynchronous writes */
    public String applyLogin() {
        return this.applyLogin;
    }

    /**
     * @param user     a login of the database
     * @param password its password
     * @return its data source through the gateway: `sgc-jdbc` to the gateway's WebSocket protocol
     */
    public DataSource login(final String user, final String password) {
        return new DriverDataSource(new SgcDriver(), jdbcUrl(), user, password);
    }

    /**
     * @param user  the role to log in as
     * @param token an access token whose claim maps to the role
     * @return a data source through the gateway's own driver that logs in with the token
     */
    public DataSource tokenLogin(final String user, final String token) {
        return new DriverDataSource(new SgcDriver(), jdbcUrl(), user, token, "accessToken");
    }

    /** @return the `sgc-jdbc` URL of the gateway, which verifies the gateway's certificate and host */
    public String jdbcUrl() {
        return "jdbc:sgc://localhost:" + this.webSocketPort + "/" + DATABASE + "?sslrootcert=" + this.authority;
    }

    /** @return the URL of the gateway's PostgreSQL protocol, which verifies the gateway's certificate and host */
    String postgresqlUrl() {
        return "jdbc:postgresql://localhost:" + this.protocolPort + "/" + DATABASE + "?sslmode=verify-full&sslrootcert="
                + this.authority + "&channelBinding=disable";
    }

    /** @return the file of the log of the gateway this test JVM started last, in the build directory of the test run */
    public static Path gatewayLog() {
        return lastLog;
    }

    private static GatewayEnvironment start(final Path gatewayJar, final TokenLogins tokens, final Path log) {
        try {
            Files.createDirectories(BUILD);
            final TestCertificateAuthority authority = TestCertificateAuthority.shared();
            final String applyPassword = secret();
            final String configurationPassword = secret();
            final String catalogPassword = secret();
            final PostgreSQLContainer database = new PostgreSQLContainer(
                    DockerImageName.parse(tokens == null ? IMAGE : AgeWithTokenValidatorImage.name())
                            .asCompatibleSubstituteFor("postgres"))
                    .withDatabaseName(DATABASE)
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverCertificate()), 0644),
                            "/certs/server.pem")
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverKey()), 0600),
                            "/certs/server.key")
                    .withCopyToContainer(Transferable.of(tokens == null ? PG_HBA : tokens.hostBasedAuthentication(),
                            0644), "/certs/pg_hba.conf")
                    .withCopyToContainer(Transferable.of(tokens == null ? "" : tokens.identities(), 0644),
                            "/certs/pg_ident.conf")
                    .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh", "-c", ENTRYPOINT))
                    .withCommand("postgres", "-c", "fsync=off", "-c", "ssl=on", "-c",
                            "ssl_cert_file=/certs/server.pem", "-c", "ssl_key_file=/var/lib/postgresql/server.key",
                            "-c", "hba_file=/certs/pg_hba.conf", "-c", "ident_file=/certs/pg_ident.conf", "-c",
                            "shared_preload_libraries=age")
                    .withLabel("net.skycomposer.semanticgraph.test-gateway", "true")
                    // Asked only where reuse is enabled, so a run without it is not warned; a database of token logins
                    // shares a network with its identity provider and is never reused.
                    .withReuse(tokens == null && TestcontainersConfiguration.getInstance().environmentSupportsReuse());
            if (tokens != null) {
                final List<String> command = new ArrayList<>(List.of(database.getCommandParts()));
                command.addAll(List.of("-c", "oauth_validator_libraries=pg_oidc_validator", "-c",
                        "pg_oidc_validator.authn_field=" + tokens.claim()));
                database.withNetwork(tokens.network()).withCommand(command.toArray(String[]::new));
            }
            BuildLock.whileHolding(Path.of(System.getProperty("java.io.tmpdir"), "semantic-graph-test-gateway.lock"),
                    database::start);
            final int port = database.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT);
            final String dbaUrl = verifiedUrl(port, DATABASE, authority);
            purge(dbaUrl, database.getUsername(), database.getPassword());
            setUp(dbaUrl, database.getUsername(), database.getPassword(), applyPassword, catalogPassword,
                    configurationPassword);
            Files.deleteIfExists(log);
            for (int attempt = 1;; attempt++) {
                final int webSocketPort = ports.next();
                final int protocolPort = ports.next();
                try {
                    final Process gateway = startGateway(gatewayJar, tokens, port, webSocketPort, protocolPort,
                            authority, applyPassword, catalogPassword, configurationPassword, log);
                    final GatewayEnvironment started = new GatewayEnvironment(database, gateway, webSocketPort,
                            protocolPort, dbaUrl, TestCertificateAuthority.gateways().caCertificate(), log);
                    started.tokens = tokens;
                    return started;
                } catch (final GatewayEnded ended) {
                    // A free port may be taken between freePort() and the gateway's bind: start once more.
                    if (attempt > 1 || !ended.portTaken()) {
                        throw ended;
                    }
                    Files.writeString(log, "\n--- The semantic graph test kit starts the gateway again on new ports: "
                            + "a port was taken before the gateway bound it.\n", StandardOpenOption.APPEND);
                }
            }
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

    /**
     * The gateway starts from its jar; jars in a {@code lib} folder beside it join its class path through Spring Boot's
     * {@code PropertiesLauncher}. GF-4, seen on gateway 0.1.2: the jar ships the Keycloak plugin without the JOSE
     * library it needs, so the build copies that library there; remove the folder once the gateway packages it.
     *
     * @param gatewayJar the gateway's jar
     * @return the arguments that start it
     */
    static List<String> launch(final Path gatewayJar) {
        final Path lib = gatewayJar.resolveSibling("lib");
        if (!Files.isDirectory(lib)) {
            return List.of("-jar", gatewayJar.toString());
        }
        return List.of("-cp", gatewayJar.toString(), "-Dloader.path=" + lib,
                "org.springframework.boot.loader.launch.PropertiesLauncher");
    }

    private static Process startGateway(final Path gatewayJar, final TokenLogins tokens, final int databasePort, final int webSocketPort, final int protocolPort,
            final TestCertificateAuthority authority, final String applyPassword, final String catalogPassword,
            final String configurationPassword, final Path log) throws IOException {
        final int serverPort = ports.next();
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
        if (tokens != null) {
            properties.put("sgc.gateway.identity.issuer", tokens.issuer());
            properties.put("sgc.gateway.identity.realm-url", tokens.realmUrl());
        }
        final Path noCredentials = ownerOnly("no-cloud-credentials", "");
        final List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--sun-misc-unsafe-memory-access=allow", "-Xmx768m"));
        command.addAll(noCloudCredentialProperties(noCredentials));
        command.addAll(launch(gatewayJar));
        properties.forEach((name, value) -> command.add("--" + name + "=" + value));
        final ProcessBuilder gateway = new ProcessBuilder(command);
        // Built from nothing: the gateway inherits no variable of the developer's shell (ADR-48).
        gateway.environment().clear();
        gateway.environment().putAll(gatewayProcessEnvironment(noCredentials));
        final Process process = gateway.redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile())).start();
        awaitReady(process, serverPort, log);
        return process;
    }

    /**
     * Waits until the gateway is ready.
     *
     * @throws GatewayEnded when the gateway ends first, with its last log lines and the path of its whole log
     */
    static void awaitReady(final Process process, final int serverPort, final Path log) {
        final HttpClient http = HttpClient.newHttpClient();
        final URI readiness = URI.create("http://localhost:" + serverPort + "/actuator/health/readiness");
        try {
            Awaitility.await("the gateway's readiness, see " + log).atMost(START_TIMEOUT)
                    .pollInterval(Duration.ofMillis(100)).ignoreExceptionsInstanceOf(IOException.class).until(() -> {
                        if (!process.isAlive()) {
                            throw ended(process.exitValue(), log);
                        }
                        return http.send(HttpRequest.newBuilder(readiness).timeout(Duration.ofSeconds(2)).build(),
                                HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
                    });
        } catch (final org.awaitility.core.ConditionTimeoutException timeout) {
            if (timeout.getCause() instanceof GatewayEnded ended) {
                throw ended;
            }
            throw timeout;
        }
    }

    static GatewayEnded ended(final int exitValue, final Path log) throws IOException {
        final List<String> lines = Files.exists(log) ? Files.readAllLines(log) : List.of();
        final List<String> last = lines.subList(Math.max(0, lines.size() - LAST_LINES), lines.size());
        return new GatewayEnded("The gateway ended with " + exitValue + " before it was ready. Its last " + last.size()
                + " log lines:\n" + String.join("\n", last) + "\nThe whole log: " + log,
                last.stream().anyMatch(line -> PORT_TAKEN.matcher(line).find()));
    }

    /** The gateway ended before it was ready; its message has its last log lines and the path of its whole log. */
    static final class GatewayEnded extends IllegalStateException {
        private static final long serialVersionUID = 1L;
        private final boolean portTaken;

        GatewayEnded(final String message, final boolean portTaken) {
            super(message);
            this.portTaken = portTaken;
        }

        /** @return whether it ended because a port it was to bind was taken */
        boolean portTaken() {
            return this.portTaken;
        }
    }

    /**
     * Stops the gateway at once, as the JVM ends: its database may be stopping at the same time, and the gateway would
     * wait for it; its data is this run's only.
     */
    private void stopAtOnce() {
        this.gateway.destroyForcibly();
        try {
            this.gateway.waitFor(10, TimeUnit.SECONDS);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void stop() {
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

    private static String verifiedUrl(final int port, final String database, final TestCertificateAuthority authority) {
        return "jdbc:postgresql://localhost:" + port + "/" + database + "?sslmode=verify-full&sslrootcert="
                + authority.caCertificate();
    }

    private static String secret() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * The environment of the gateway's process, built from nothing rather than inherited: the cloud credential files
     * point at an empty file and the instance metadata is turned off, so the gateway never loads a developer's cloud
     * credentials (ADR-48).
     *
     * @param noCredentials an empty file
     * @return the whole environment of the gateway's process
     */
    // [impl -> dsn~tests-never-load-cloud-credentials~1]
    static Map<String, String> gatewayProcessEnvironment(final Path noCredentials) {
        return Map.of("AWS_CONFIG_FILE", noCredentials.toString(), "AWS_SHARED_CREDENTIALS_FILE",
                noCredentials.toString(), "AWS_EC2_METADATA_DISABLED", "true");
    }

    /**
     * @param noCredentials an empty file
     * @return the system properties of the gateway's JVM that point the cloud SDK at no credentials (ADR-48)
     */
    // [impl -> dsn~tests-never-load-cloud-credentials~1]
    static List<String> noCloudCredentialProperties(final Path noCredentials) {
        return List.of("-Daws.configFile=" + noCredentials, "-Daws.sharedCredentialsFile=" + noCredentials,
                "-Daws.disableEc2Metadata=true");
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

    /** Picks a port for the gateway to bind; a test replaces it to hand out a taken port first. */
    @FunctionalInterface
    interface Ports {
        int next() throws IOException;
    }

    /** The ports of the next start: free ones, unless a test replaced them ({@link #withPorts}). */
    private static Ports ports = GatewayEnvironment::freePort;

    /**
     * Starts the next gateway with other ports, as a test of a taken port does; only while no lease is held.
     *
     * @param chosen the ports to hand out
     * @return what restores the free ports
     */
    static synchronized AutoCloseable withPorts(final Ports chosen) {
        if (LEASE.current() != null) {
            throw new IllegalStateException("A gateway runs already; its ports cannot change.");
        }
        ports = chosen;
        return () -> {
            synchronized (GatewayEnvironment.class) {
                ports = GatewayEnvironment::freePort;
            }
        };
    }

    static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
