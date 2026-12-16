package net.skycomposer.semanticgraph.hibernate.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.cfg.Configuration;
import org.hibernate.resource.jdbc.spi.StatementInspector;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.test.GatewayStandIn;

/** The glue of {@code gateway-persistence-configurer}: the Hibernate settings a client application's session factory gets. */
public class GatewayPersistenceSteps {
    private final List<Concept> concepts = new ArrayList<>();
    private String url;
    private final Map<String, Object> properties = new HashMap<>();
    private final GatewayStandIn gateway = GatewayLevel.gateway();
    private SessionFactory sessionFactory;
    private RuntimeException failure;

    @After
    public void closeHibernate() {
        if (this.sessionFactory != null) {
            this.sessionFactory.close();
        }
    }

    @Given("the gateway answers every write without a row count")
    public void theGatewayAnswersWithoutRowCount() {
        this.gateway.answerEveryWriteWithoutRowCount();
    }

    // [at -> scn~persistence.gateway-persistence-configurer-accepts-the-gateways-answer-to-an-asynchronous-write~1]
    @When("the application saves the shipment {string} in a transaction")
    public void theApplicationSavesTheShipment(final String id) {
        inTransaction(new Shipment(id));
    }

    // [at -> scn~persistence.gateway-persistence-configurer-checks-the-row-count-of-a-synchronous-write~1]
    @When("the application saves the customer {string} in a transaction")
    public void theApplicationSavesTheCustomer(final String id) {
        inTransaction(new Customer(id));
    }

    // [at -> scn~persistence.gateway-persistence-configurer-refuses-a-transaction-with-asynchronous-and-synchronous-writes~1]
    @When("the application saves the shipment {string} and the customer {string} in one transaction")
    public void theApplicationSavesBoth(final String shipment, final String customer) {
        inTransaction(new Shipment(shipment), new Customer(customer));
    }

    // [at -> scn~persistence.gateway-persistence-configurer-refuses-a-version-attribute-of-an-aggregate-with-asynchronous-writes~1]
    @When("Hibernate starts with the entity {string}, which has a version attribute")
    public void hibernateStartsWithAVersionedEntity(final String entity) {
        try {
            sessionFactory(VersionedShipment.class);
        } catch (final RuntimeException exception) {
            this.failure = exception;
        }
    }

    @Then("the transaction commits")
    public void theTransactionCommits() {
        assertThat(this.failure).isNull();
    }

    @Then("every statement sent for the table {string} starts with {string}")
    public void everyStatementStartsWith(final String table, final String prefix) {
        assertThat(this.gateway.statements()).filteredOn(sql -> names(sql, table)).isNotEmpty()
                .allMatch(sql -> sql.startsWith(prefix));
    }

    @Then("the transaction fails because no row was written")
    public void theTransactionFailsBecauseNoRowWasWritten() {
        assertThat(this.failure).isNotNull();
        assertThat(causes(this.failure)).anyMatch(message -> message.contains("row count"));
    }

    @Then("Hibernate refuses to start with the error {string}")
    public void hibernateRefusesToStart(final String code) {
        assertThat(semanticGraphException()).extracting(SemanticGraphException::code).isEqualTo(code);
    }

    @Then("the transaction is refused with the error {string}")
    public void theTransactionIsRefused(final String code) {
        assertThat(semanticGraphException()).extracting(SemanticGraphException::code).isEqualTo(code);
    }

    @Then("no statement is sent for the table {string}")
    public void noStatementIsSentFor(final String table) {
        assertThat(this.gateway.statements()).noneMatch(sql -> names(sql, table));
    }

    private void inTransaction(final Object... aggregates) {
        final SessionFactory factory = sessionFactory(Shipment.class, Customer.class);
        try {
            factory.inTransaction(session -> {
                for (final Object aggregate : aggregates) {
                    session.persist(aggregate);
                }
            });
        } catch (final RuntimeException exception) {
            this.failure = exception;
        }
    }

    private SessionFactory sessionFactory(final Class<?>... entities) {
        hibernateIsConfigured();
        final Configuration configuration = new Configuration();
        for (final Class<?> entity : entities) {
            configuration.addAnnotatedClass(entity);
        }
        this.properties.forEach(configuration.getProperties()::put);
        GatewayLevel.settings().forEach(configuration.getProperties()::put);
        configuration.getProperties().put(AvailableSettings.JAKARTA_NON_JTA_DATASOURCE, this.gateway);
        // Without metadata at startup, Hibernate learns the database from its name and version, not a dialect setting.
        configuration.getProperties().put(AvailableSettings.JAKARTA_HBM2DDL_DB_NAME, "PostgreSQL");
        configuration.getProperties().put(AvailableSettings.JAKARTA_HBM2DDL_DB_MAJOR_VERSION, "18");
        configuration.getProperties().put(AvailableSettings.ALLOW_METADATA_ON_BOOT, false);
        this.sessionFactory = configuration.buildSessionFactory();
        return this.sessionFactory;
    }

    private SemanticGraphException semanticGraphException() {
        Throwable cause = this.failure;
        while (cause != null && !(cause instanceof SemanticGraphException)) {
            cause = cause.getCause();
        }
        assertThat(cause).as("a refusal of the semantic graph composer in %s", this.failure).isNotNull();
        return (SemanticGraphException) cause;
    }

    /** @return whether the statement names the table, with or without its schema */
    private static boolean names(final String sql, final String table) {
        return sql.contains(" " + table + " ") || sql.contains("." + table + " ");
    }

    private static List<String> causes(final Throwable failure) {
        final List<String> messages = new ArrayList<>();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            messages.add(String.valueOf(cause.getMessage()));
        }
        return messages;
    }

    @Given("the data source URL {string}")
    public void theDataSourceUrl(final String jdbcUrl) {
        this.url = jdbcUrl;
    }

    @Given("the aggregate {string} with identity {string} has asynchronous writes")
    public void anAsynchronousAggregate(final String name, final String identity) {
        this.concepts.add(aggregate(name, identity, true));
    }

    @Given("the aggregate {string} with identity {string} has synchronous writes")
    public void aSynchronousAggregate(final String name, final String identity) {
        this.concepts.add(aggregate(name, identity, false));
    }

    // [at -> scn~persistence.gateway-persistence-configurer-chooses-the-postgresql-dialect-for-an-sgc-jdbc-url~1]
    // [at -> scn~persistence.gateway-persistence-configurer-marks-the-writes-of-an-aggregate-with-asynchronous-writes~1]
    // [at -> scn~persistence.gateway-persistence-configurer-leaves-the-writes-of-other-aggregates-synchronous~1]
    @When("Hibernate is configured for the semantic graph")
    public void hibernateIsConfigured() {
        SemanticGraphHibernateProperties.apply(this.properties, this.url,
                new SemanticModel("urn:x#", "x", this.concepts, List.of()));
    }

    // [at -> scn~persistence.gateway-persistence-configurer-warns-of-asynchronous-writes-behind-an-sgc-jdbc-url~1]
    @Then("the application is warned with {string}")
    public void theApplicationIsWarned(final String code) {
        assertThat(SemanticGraphHibernateProperties.warnings(this.url, model())).singleElement()
                .asString().startsWith(code + ":");
    }

    // [at -> scn~persistence.gateway-persistence-configurer-writes-asynchronously-through-the-gateways-postgresql-protocol~1]
    @Then("the application is not warned")
    public void theApplicationIsNotWarned() {
        assertThat(SemanticGraphHibernateProperties.warnings(this.url, model())).isEmpty();
    }

    private SemanticModel model() {
        return new SemanticModel("urn:x#", "x", this.concepts, List.of());
    }

    @Then("Hibernate uses the dialect {string}")
    public void hibernateUsesTheDialect(final String dialect) {
        assertThat(this.properties).containsEntry(AvailableSettings.DIALECT, dialect);
    }

    @Then("the statement {string} is sent as {string}")
    public void theStatementIsSentAs(final String statement, final String sent) {
        assertThat(inspector().inspect(statement)).isEqualTo(sent);
    }

    @Then("the statement {string} is sent unchanged")
    public void theStatementIsSentUnchanged(final String statement) {
        assertThat(inspector().inspect(statement)).isEqualTo(statement);
    }

    private StatementInspector inspector() {
        return (StatementInspector) this.properties.get(AvailableSettings.STATEMENT_INSPECTOR);
    }

    private static Concept aggregate(final String name, final String identity, final boolean asynchronous) {
        return new Concept(name, "com.example.shop." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute(identity, Datatype.TEXT, true), List.of(), List.of(), List.of(), asynchronous);
    }
}
