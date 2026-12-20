package net.skycomposer.semanticgraph.gateway.switching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.jdbc.core.JdbcTemplate;

import io.cucumber.java.After;
import io.cucumber.java.AfterAll;
import io.cucumber.java.Scenario;
import io.cucumber.java.Before;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphExtension;

/**
 * The steps of {@code model-version-switcher} on a real gateway: clients of two releases of {@link Releases} write
 * through it while the newer one's Flyway migrates the schema.
 */
public class ModelVersionSwitchSteps {
    /** Writes of each previous-release client, every tenth subscriber resent as after a lost answer. */
    private static final int WRITES = 200;
    private static final int NEW_WRITES = 20;

    private static GatewayEnvironment gateway;

    private Releases releases;
    private TestSchema schema;
    private ReleaseClient previous;
    private ExecutorService writers;
    private final List<Future<Integer>> writing = new ArrayList<>();
    private final AtomicInteger written = new AtomicInteger();
    private final List<Integer> applied = new ArrayList<>();
    private RuntimeException failure;

    @BeforeAll
    public static void leaseTheGateway() {
        gateway = GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(System.getProperty(
                SemanticGraphExtension.GATEWAY_JAR)));
    }

    /** Names the log of the gateway a failed scenario used, so its cause is one file away. */
    @After(order = Integer.MAX_VALUE)
    public void nameTheGatewayLog(final Scenario scenario) {
        if (scenario.isFailed()) {
            scenario.log("The log of the gateway this scenario used: " + gateway.log());
        }
    }

    @AfterAll
    public static void releaseTheGateway() {
        GatewayEnvironment.release();
    }

    @Before
    public void aSchema() {
        this.releases = new Releases();
        this.schema = gateway.isolated("switch");
    }

    @After
    public void stop() throws IOException {
        if (this.writers != null) {
            this.writers.shutdownNow();
        }
        this.releases.close();
    }

    @Given("clients of release 2 write subscribers asynchronously and notices synchronously through the gateway")
    public void previousClientsWrite() {
        startAt(2);
        this.previous = new ReleaseClient(this.schema.postgresqlDataSource(), this.releases.model(2),
                this.schema.schema(), Releases.LEFT_OUT_BY_RELEASE_2);
        this.writers = Executors.newFixedThreadPool(2);
        this.writing.add(this.writers.submit(writer(index -> {
            this.previous.subscribe("r2-" + index);
            if (index % 10 == 0) {
                this.previous.subscribe("r2-" + index);
            }
        })));
        this.writing.add(this.writers.submit(writer(index -> this.previous.notice("r2-" + index))));
        await("the first writes of release 2").atMost(Duration.ofSeconds(30)).until(() -> this.written.get() >= 20);
    }

    @Given("release 3 removes the attribute {string}, deprecated in release 2 and no longer used by its client")
    public void release3Removes(final String member) {
        assertThat(this.releases.model(2).requireConcept("Subscriber").attributes())
                .anySatisfy(attribute -> assertThat(attribute.name() + attribute.deprecated()).isEqualTo("nicknametrue"));
        assertThat(this.releases.model(3).requireConcept("Subscriber").attributes())
                .noneMatch(attribute -> attribute.name().equals("nickname"));
        assertThat(member).isEqualTo("Subscriber.nickname");
    }

    // [at -> scn~persistence.model-version-switcher-roll-out-a-version-while-the-previous-one-keeps-writing~1]
    // [itest -> dsn~every-model-version-switches-without-a-pause~1]
    @When("a client of release 3 starts and applies its migration while they write")
    public void release3Starts() throws Exception {
        assertThat(start(3)).isEqualTo(1);
        assertThat(this.written.get()).as("the writes of release 2 when the migration ended").isLessThan(2 * WRITES);
        final ReleaseClient next = new ReleaseClient(this.schema.postgresqlDataSource(), this.releases.model(3),
                this.schema.schema(), Set.of());
        for (int index = 0; index < NEW_WRITES; index++) {
            next.subscribe("r3-" + index);
            next.notice("r3-" + index);
        }
        for (final Future<Integer> writer : this.writing) {
            assertThat(writer.get()).isEqualTo(WRITES);
        }
    }

    @Then("every write of the release 2 clients, buffered and resent ones included, is applied once")
    public void previousWritesAppliedOnce() {
        await("the apply of every write").atMost(Duration.ofSeconds(60)).untilAsserted(() -> {
            assertThat(count("subscriber", "r2-%")).isEqualTo(WRITES);
            assertThat(count("notice", "r2-%")).isEqualTo(WRITES);
        });
        assertThat(this.previous.warnings()).filteredOn(warning -> warning.contains("already"))
                .hasSize(WRITES / 10);
        assertThat(rows().queryForList("SELECT column_name FROM information_schema.columns WHERE table_schema = ?"
                + " AND table_name = 'subscriber'", String.class, this.schema.schema())).doesNotContain("nickname");
    }

    @Then("every write of the release 3 client is applied once")
    public void nextWritesAppliedOnce() {
        await("the apply of release 3's writes").atMost(Duration.ofSeconds(60)).untilAsserted(() -> {
            assertThat(count("subscriber", "r3-%")).isEqualTo(NEW_WRITES);
            assertThat(count("notice", "r3-%")).isEqualTo(NEW_WRITES);
        });
    }

    @Given("the database of the schema is at release {int}")
    public void atRelease(final int release) {
        startAt(release);
    }

    // [at -> scn~persistence.model-version-switcher-refuse-to-start-against-a-database-two-versions-ahead~1]
    @When("a client of release {int} starts")
    public void clientStarts(final int release) {
        try {
            start(release);
        } catch (final RuntimeException exception) {
            this.failure = exception;
        }
    }

    @Then("the start fails with the error {string}, which names the releases {int} and {int}")
    public void startFails(final String code, final int client, final int database) {
        assertThatThrownBy(() -> {
            throw this.failure;
        }).isInstanceOf(SemanticGraphException.class).hasMessageStartingWith(code)
                .hasMessageContaining("release " + database).hasMessageContaining("client's release " + client);
    }

    // [at -> scn~persistence.model-version-switcher-migrates-once-when-two-clients-start-together~1]
    @When("two clients of release {int} start at the same time")
    public void twoClientsStart(final int release) throws Exception {
        final ExecutorService clients = Executors.newFixedThreadPool(2);
        try {
            final List<Callable<Integer>> starts = List.of(() -> start(release), () -> start(release));
            for (final Future<Integer> started : clients.invokeAll(starts)) {
                this.applied.add(started.get());
            }
        } finally {
            clients.shutdown();
        }
    }

    @Then("the migration of release {int} is applied once")
    public void appliedOnce(final int release) {
        assertThat(this.applied).containsExactlyInAnyOrder(0, 1);
        assertThat(rows().queryForObject("SELECT count(*) FROM " + this.schema.schema() + "."
                + SemanticGraphMigrations.HISTORY_TABLE + " WHERE version = ?", Integer.class,
                String.valueOf(release))).isEqualTo(1);
    }

    private void startAt(final int release) {
        SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                this.releases.classPath(release));
    }

    private int start(final int release) {
        return SemanticGraphMigrations.apply(this.schema.dataSource(), Optional.of(this.schema.schema()),
                this.releases.classPath(release)).migrationsExecuted;
    }

    private Callable<Integer> writer(final Write write) {
        return () -> {
            for (int index = 0; index < WRITES; index++) {
                write.write(index);
                this.written.incrementAndGet();
            }
            return WRITES;
        };
    }

    private int count(final String table, final String identity) {
        final String column = table.equals("subscriber") ? "subscriber_id" : "notice_id";
        return rows().queryForObject("SELECT count(*) FROM " + this.schema.schema() + "." + table + " WHERE " + column
                + " LIKE ?", Integer.class, identity);
    }

    private JdbcTemplate rows() {
        return new JdbcTemplate(this.schema.postgresqlDataSource());
    }

    /** One write of a writer. */
    @FunctionalInterface
    private interface Write {
        void write(int index);
    }
}
