package net.skycomposer.semanticgraph.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.ConnectionKind;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepository;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/**
 * The glue of {@code connection-detector}: the repositories start on the database's own driver, the gateway's
 * PostgreSQL protocol, or the gateway's own driver, each scenario in a schema of its own (ADR-53).
 */
public class ConnectionDetectorSteps {
    private TestSchema schema;
    private RecordingDataSource session;
    private final List<Concept> concepts = new ArrayList<>();
    private String configured = "";
    private SemanticGraphRepositories repositories;
    private SemanticGraphException refused;
    private Wallet stale;

    @After
    public void closeTheSession() {
        if (this.session != null) {
            this.session.close();
        }
    }

    @Given("the aggregate {string} with asynchronous writes and a version")
    public void wallets(final String wallet) {
        assertThat(wallet).isEqualTo("Wallet");
        final Concept concept = RepositoryModels.wallet();
        assertThat(concept.asynchronousWrites()).isTrue();
        assertThat(concept.versionAttribute()).isPresent();
        this.concepts.add(concept);
    }

    @Given("the setting {string} is {string}")
    public void setting(final String setting, final String value) {
        assertThat(setting).isEqualTo("semantic-graph.connection");
        this.configured = value;
    }

    // [at -> scn~persistence.connection-detector-tells-the-gateway-from-the-database~1]
    // [at -> scn~persistence.connection-detector-writes-asynchronous-aggregates-synchronously-on-the-database~1]
    // [at -> scn~persistence.connection-detector-refuses-a-configured-connection-that-disagrees~1]
    // [itest -> dsn~the-databases-own-driver-as-a-second-connection~1]
    @When("^the repositories start on (the database's own driver|the gateway's PostgreSQL protocol|the gateway's own driver)$")
    public void start(final String connection) throws SQLException {
        this.schema = RepositoryThroughTheGatewaySteps.gateway().isolated("connection");
        final DataSource dataSource = switch (connection) {
            case "the database's own driver" -> this.schema.databaseDataSource();
            case "the gateway's PostgreSQL protocol" -> this.schema.postgresqlDataSource();
            default -> this.schema.dataSource();
        };
        final SemanticModel model = new SemanticModel("urn:x#", "x", List.copyOf(this.concepts), List.of());
        if (!this.concepts.isEmpty()) {
            this.session = new RecordingDataSource(dataSource);
            new SemanticGraphTemplate(new JdbcTemplate(this.session.dataSource()), new SemanticGraphTranslator(model,
                    new PostgresqlDatabase(), Optional.of(this.schema.schema()), this.schema.graph()))
                    .createRelationalSchema();
        }
        final DataSource used = this.session != null ? this.session.dataSource() : dataSource;
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> this.repositories =
                new SemanticGraphRepositories(used, model, new PostgresqlDatabase(), Optional.of(this.schema.schema()),
                        Wallet.class).connection(this.configured));
    }

    @Then("^they write through (the database|the gateway)$")
    public void writeThrough(final String kind) {
        assertThat(this.refused).isNull();
        assertThat(this.repositories.connectionKind()).isEqualTo("the database".equals(kind) ? ConnectionKind.DATABASE
                : ConnectionKind.GATEWAY);
        assertThat(this.repositories.warnings()).isEmpty();
    }

    @Then("they warn once with {string} naming {string}")
    public void warnOnce(final String code, final String aggregate) {
        assertThat(this.refused).isNull();
        assertThat(this.repositories.connectionKind()).isEqualTo(ConnectionKind.DATABASE);
        assertThat(this.repositories.warnings()).singleElement().satisfies(warning -> assertThat(warning)
                .startsWith(code).contains(aggregate));
    }

    @When("the application saves the wallet {string} holding {int}")
    public void save(final String wallet, final int balance) {
        wallets().save(new Wallet(wallet, balance));
        this.stale = wallets().findById(wallet).orElseThrow();
    }

    @Then("finding {string} at once gives {int} at version {int}, and no statement carried the gateway's marker")
    public void foundAtOnce(final String wallet, final int balance, final int version) {
        final Wallet found = wallets().findById(wallet).orElseThrow();
        assertThat(found.balance).isEqualByComparingTo(BigDecimal.valueOf(balance));
        assertThat(found.version).isEqualTo(version);
        assertThat(this.session.statements()).isNotEmpty().noneMatch(statement -> statement.contains("sgc:"));
    }

    @Then("a save of a stale copy of {string} fails with {string} naming {string} and {string}")
    public void staleSave(final String wallet, final String code, final String aggregate, final String identity) {
        final Wallet current = wallets().findById(wallet).orElseThrow();
        current.balance = BigDecimal.ONE;
        wallets().save(current);
        this.stale.balance = BigDecimal.TEN;
        final SemanticGraphException failed = catchThrowableOfType(SemanticGraphException.class,
                () -> wallets().save(this.stale));
        assertThat(failed).isNotNull();
        assertThat(failed.code()).isEqualTo(code);
        assertThat(failed.getMessage()).contains(aggregate, identity);
    }

    @Then("the start fails with {string} naming {string} and {string}")
    public void startFails(final String code, final String configuredKind, final String actual) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains("\"" + configuredKind + "\"", actual);
    }

    private SemanticGraphRepository<Wallet, String> wallets() {
        return this.repositories.repository(Wallet.class);
    }
}
