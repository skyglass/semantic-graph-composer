package net.skycomposer.semanticgraph.spring.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.spring.CompiledModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphAutoConfiguration;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.query.SemanticQuery;

/** The glue of {@code spring-boot-configurer}: a Spring Boot application context with the auto-configuration. */
public class SpringBootSteps {
    private ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SemanticGraphAutoConfiguration.class));
    private SemanticGraphTranslator translator;
    private final Map<String, Object> hibernate = new HashMap<>();

    @Given("a Spring Boot application whose build compiled the semantic model of the aggregate {string} with identity {string} and asynchronous writes")
    public void anApplication(final String aggregate, final String identity) {
        this.runner = this.runner.withClassLoader(CompiledModel.of(aggregate, identity, true));
    }

    @Given("its data source URL {string}")
    public void itsDataSourceUrl(final String url) {
        this.runner = this.runner.withPropertyValues("spring.datasource.url=" + url);
    }

    // [at -> scn~persistence.spring-boot-configurer-configures-the-semantic-graph-from-the-compiled-model~1]
    @When("the application starts")
    public void theApplicationStarts() {
        this.runner.run(context -> {
            assertThat(context).hasNotFailed();
            this.translator = context.getBean(SemanticGraphTranslator.class);
            context.getBean(HibernatePropertiesCustomizer.class).customize(this.hibernate);
        });
    }

    @Then("it translates a query from {string} into SQL and into Cypher")
    public void itTranslatesAQuery(final String concept) {
        assertThat(this.translator.toSql(SemanticQuery.from(concept)).statement()).contains("FROM \"customer\" t0");
        assertThat(this.translator.toCypher(SemanticQuery.from(concept)).cypher()).startsWith("MATCH (n0:" + concept + ")");
    }

    @Then("Hibernate uses the dialect {string} and marks the writes of {string} as asynchronous")
    public void hibernateIsSetUp(final String dialect, final String table) {
        assertThat(this.hibernate).containsEntry(AvailableSettings.DIALECT, dialect);
        final StatementInspector inspector = (StatementInspector) this.hibernate.get(AvailableSettings.STATEMENT_INSPECTOR);
        assertThat(inspector.inspect("insert into " + table + " (customer_id) values (?)"))
                .startsWith("/* sgc: async */ ");
    }
}
