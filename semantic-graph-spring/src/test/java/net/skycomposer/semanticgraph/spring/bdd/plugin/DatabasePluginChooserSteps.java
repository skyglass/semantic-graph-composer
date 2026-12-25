package net.skycomposer.semanticgraph.spring.bdd.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.spring.DatabasePlugins;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabases;

/** The glue of {@code database-plugin-chooser}: stand-in plugins, and the library's own on the class path. */
public class DatabasePluginChooserSteps {
    private final List<SqlDatabase> plugins = new ArrayList<>();
    private Optional<DataSource> dataSource = Optional.empty();
    private Optional<String> builtFor = Optional.empty();
    private SqlDatabase chosen;
    private SemanticGraphException refused;

    @Given("the class path has the library's own plugins")
    public void ownPlugins() {
        this.plugins.addAll(SqlDatabases.onTheClassPath(getClass().getClassLoader()));
    }

    @Given("the class path has the plugins of {string}")
    public void onePlugin(final String product) {
        this.plugins.add(plugin(product, SqlDatabase.SPI_VERSION));
    }

    @Given("the class path has the plugins of {string} and {string}")
    public void twoPlugins(final String first, final String second) {
        this.plugins.add(plugin(first, SqlDatabase.SPI_VERSION));
        this.plugins.add(plugin(second, SqlDatabase.SPI_VERSION));
    }

    @Given("the class path has the plugins of {string} and {string}, the plugin of {string} built against version {int}")
    public void anOlderPlugin(final String first, final String second, final String older, final int version) {
        this.plugins.add(plugin(first, first.equals(older) ? version : SqlDatabase.SPI_VERSION));
        this.plugins.add(plugin(second, second.equals(older) ? version : SqlDatabase.SPI_VERSION));
    }

    @Given("the data source reaches a database that reports itself as {string}")
    public void reports(final String product) {
        final DatabaseMetaData metaData = proxy(DatabaseMetaData.class, (method, arguments) ->
                "getDatabaseProductName".equals(method) ? product : null);
        final Connection connection = proxy(Connection.class, (method, arguments) -> "getMetaData".equals(method)
                ? metaData : null);
        this.dataSource = Optional.of(proxy(DataSource.class, (method, arguments) -> "getConnection".equals(method)
                ? connection : null));
    }

    @Given("the migrations were generated for {string}")
    public void builtFor(final String product) {
        this.builtFor = Optional.of(product);
    }

    // [at -> scn~persistence.database-plugin-chooser-chooses-the-only-plugin-on-the-class-path~1]
    // [at -> scn~persistence.database-plugin-chooser-chooses-the-plugin-of-the-database-the-connection-reports~1]
    // [at -> scn~persistence.database-plugin-chooser-refuses-two-plugins-for-one-database~1]
    @When("the application starts without the setting {string}")
    public void startWithout(final String setting) {
        start("");
    }

    // [at -> scn~persistence.database-plugin-chooser-chooses-the-plugin-of-the-configured-database~1]
    // [at -> scn~persistence.database-plugin-chooser-refuses-a-database-no-plugin-generates~1]
    // [at -> scn~persistence.database-plugin-chooser-refuses-a-plugin-of-another-interface-version~1]
    // [at -> scn~persistence.database-plugin-chooser-refuses-a-database-other-than-the-migrations-were-generated-for~1]
    @When("the application starts with the setting {string} set to {string}")
    public void startWith(final String setting, final String database) {
        assertThat(setting).isEqualTo("semantic-graph.database");
        start(database);
    }

    @Then("its statements and migrations come from the plugin of {string}")
    public void chosen(final String product) {
        assertThat(this.refused).isNull();
        assertThat(this.chosen.product()).isEqualTo(product);
    }

    @Then("the start fails with {string} naming {string}")
    public void failsNaming(final String code, final String named) {
        failsNaming(code, List.of(named));
    }

    @Then("the start fails with {string} naming {string} and {string}")
    public void failsNaming(final String code, final String first, final String second) {
        failsNaming(code, List.of(first, second));
    }

    @Then("the start fails with {string} naming {string}, {string}, and {string}")
    public void failsNaming(final String code, final String first, final String second, final String third) {
        failsNaming(code, List.of(first, second, third));
    }

    private void failsNaming(final String code, final List<String> named) {
        assertThat(this.refused).isNotNull();
        assertThat(this.refused.code()).isEqualTo(code);
        assertThat(this.refused.getMessage()).contains(named);
    }

    private void start(final String configured) {
        this.refused = catchThrowableOfType(SemanticGraphException.class, () -> this.chosen = DatabasePlugins.choose(
                this.plugins, configured, this.dataSource, this.builtFor));
    }

    /** A stand-in plugin: it names its database and the version of the plugin interface it was built against. */
    private static SqlDatabase plugin(final String product, final int version) {
        return proxy(SqlDatabase.class, (method, arguments) -> switch (method) {
            case "product" -> product;
            case "spiVersion" -> version;
            case "toString" -> product + "Plugin";
            default -> null;
        });
    }

    private interface Answer {
        Object answer(String method, Object[] arguments);
    }

    private static <T> T proxy(final Class<T> type, final Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, arguments) -> answer.answer(method.getName(), arguments)));
    }
}
