package net.skycomposer.semanticgraph.hibernate.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;

/** The glue of {@code gateway-persistence-configurer}: the Hibernate settings a client application's session factory gets. */
public class GatewayPersistenceSteps {
    private final List<Concept> concepts = new ArrayList<>();
    private String url;
    private final Map<String, Object> properties = new HashMap<>();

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
