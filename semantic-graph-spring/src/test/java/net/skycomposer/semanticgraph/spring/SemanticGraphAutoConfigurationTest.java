package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;

import javax.sql.DataSource;

import org.hibernate.cfg.AvailableSettings;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.transaction.PlatformTransactionManager;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

// [utest -> dsn~spring-boot-auto-configuration~1]
class SemanticGraphAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SemanticGraphAutoConfiguration.class,
                    SemanticGraphTransactionManagerAutoConfiguration.class))
            .withClassLoader(CompiledModel.of("Customer", "customerId", false));

    @Test
    void loadsTheModelAndOffersTheTranslatorWithoutADataSource() {
        this.runner.run(context -> {
            assertThat(context.getBean(SemanticModel.class).concept("Customer")).isPresent();
            assertThat(context).hasSingleBean(SemanticGraphTranslator.class).doesNotHaveBean(SemanticGraphTemplate.class);
        });
    }

    @Test
    void offersTheTemplateOnTheDataSourceAndTheGraphNameFromTheSettings() {
        this.runner.withBean(DataSource.class, SimpleDriverDataSource::new)
                .withPropertyValues("semantic-graph.graph=shop_graph").run(context -> {
                    assertThat(context).hasSingleBean(SemanticGraphTemplate.class);
                    assertThat(context.getBean(SemanticGraphTranslator.class).graphSchema().getFirst())
                            .contains("'shop_graph'");
                });
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void bindsTheDeadlineOfAsynchronousTransactionsWithItsDefault() {
        this.runner.run(context -> assertThat(context.getBean(SemanticGraphProperties.class).async().deadline())
                .isEqualTo(java.time.Duration.ofSeconds(30)));
        this.runner.withPropertyValues("semantic-graph.async.deadline=2s").run(context -> assertThat(context
                .getBean(SemanticGraphProperties.class).async().deadline()).isEqualTo(java.time.Duration.ofSeconds(2)));
    }

    // [utest -> dsn~sql-generated-by-a-module-per-database~1]
    @Test
    void choosesThePluginOfTheConfiguredDatabase() {
        this.runner.withPropertyValues("semantic-graph.database=postgresql").run(context -> assertThat(context
                .getBean(SqlDatabase.class).product()).isEqualTo("PostgreSQL"));
    }

    // [utest -> dsn~the-databases-own-driver-as-a-second-connection~1]
    @Test
    void bindsTheConfiguredConnectionEmptyByDefault() {
        this.runner.run(context -> assertThat(context.getBean(SemanticGraphProperties.class).connection()).isEmpty());
        this.runner.withPropertyValues("semantic-graph.connection=database").run(context -> assertThat(context
                .getBean(SemanticGraphProperties.class).connection()).isEqualTo("database"));
    }

    @Test
    void offersThePostgresqlModuleAndAMigratorThatWaitsForGeneratedMigrations() {
        this.runner.withBean(DataSource.class, SimpleDriverDataSource::new).run(context -> {
            assertThat(context.getBean(SqlDatabase.class)).isInstanceOf(PostgresqlDatabase.class);
            assertThat(context).hasBean("semanticGraphMigrator");
        });
    }

    @Test
    void appliesNoMigrationWhenTheApplicationTurnsThemOff() {
        this.runner.withBean(DataSource.class, SimpleDriverDataSource::new)
                .withPropertyValues("semantic-graph.migrations.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean("semanticGraphMigrator"));
    }

    @Test
    void refusesANativeQueryTheClassPathDoesNotHave() {
        this.runner.withBean(DataSource.class, SimpleDriverDataSource::new).run(context -> assertThatThrownBy(
                () -> context.getBean(SemanticGraphTemplate.class).nativeQuery("missing", Map.of()))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-SPR-1:")
                .hasMessageContaining("semanticgraph/queries/missing.sql"));
    }

    // [utest -> dsn~stale-asynchronous-saves-refused-at-apply~1]
    @Test
    void offersTheTransactionManagerThatAnswersARefusedCommitAndGivesWayToTheApplicationsOwn() {
        this.runner.withBean(DataSource.class, SimpleDriverDataSource::new).run(context -> assertThat(context)
                .hasSingleBean(SemanticGraphTransactionManager.class));
        this.runner.withBean(DataSource.class, SimpleDriverDataSource::new)
                .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(
                        new SimpleDriverDataSource()))
                .run(context -> assertThat(context).doesNotHaveBean(SemanticGraphTransactionManager.class)
                        .hasSingleBean(PlatformTransactionManager.class));
    }

    @Test
    void givesWayToTheApplicationsOwnModel() {
        this.runner.withBean(SemanticModel.class, SemanticModel::empty)
                .run(context -> assertThat(context.getBean(SemanticModel.class).concepts()).isEmpty());
    }

    @Test
    void addsNoInspectorWithoutAsynchronousWritesAndNoDialectForAnotherDriver() {
        this.runner.withPropertyValues("spring.datasource.url=jdbc:postgresql://db/shop").run(context -> {
            final Map<String, Object> properties = new HashMap<>();
            context.getBean(HibernatePropertiesCustomizer.class).customize(properties);
            assertThat(properties).doesNotContainKeys(AvailableSettings.DIALECT, AvailableSettings.STATEMENT_INSPECTOR);
        });
    }
}
