package net.skycomposer.semanticgraph.spring;

import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationInitializer;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * Configures the semantic graph composer in a Spring Boot application (ADR-11): the semantic model the build put on
 * the class path, the SQL module of the database (PostgreSQL), the translator, the template on the application's data source, and,
 * with Hibernate, the settings for SQL Gateway Composer. Every bean gives way to one the application defines.
 */
@AutoConfiguration(afterName = {"org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration"})
@EnableConfigurationProperties(SemanticGraphProperties.class)
public class SemanticGraphAutoConfiguration {
    /**
     * @param resourceLoader the application's resource loader
     * @return the semantic model of the class path
     */
    @Bean
    @ConditionalOnMissingBean
    // [impl -> dsn~spring-boot-auto-configuration~1]
    public SemanticModel semanticModel(final ResourceLoader resourceLoader) {
        return SemanticModels.load(resourceLoader.getClassLoader());
    }

    /**
     * @param resourceLoader the application's resource loader, whose class path has the database plugins
     * @param properties     the settings: {@code semantic-graph.database}
     * @param dataSource     the application's data source, asked for its database only when several plugins are found
     * @return the plugin that generates the SQL of the application's database (ADR-33)
     */
    @Bean
    @ConditionalOnMissingBean
    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    public SqlDatabase semanticGraphSqlDatabase(final ResourceLoader resourceLoader,
            final SemanticGraphProperties properties, final ObjectProvider<DataSource> dataSource) {
        return DatabasePlugins.choose(resourceLoader.getClassLoader(), properties.database(),
                Optional.ofNullable(dataSource.getIfAvailable()));
    }

    /**
     * @param model      the semantic model
     * @param database   the module of the database
     * @param properties the settings
     * @return the translator of the semantic model
     */
    @Bean
    @ConditionalOnMissingBean
    public SemanticGraphTranslator semanticGraphTranslator(final SemanticModel model, final SqlDatabase database,
            final SemanticGraphProperties properties) {
        return new SemanticGraphTranslator(model, database,
                properties.schema().isBlank() ? Optional.empty() : Optional.of(properties.schema()),
                properties.graph());
    }

    /**
     * @param dataSource the application's data source
     * @param translator the translator
     * @param properties the settings, with the limits of a semantic query
     * @return the template that runs semantic queries through the data source
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnSingleCandidate(DataSource.class)
    public SemanticGraphTemplate semanticGraphTemplate(final DataSource dataSource,
            final SemanticGraphTranslator translator, final SemanticGraphProperties properties) {
        return new SemanticGraphTemplate(new JdbcTemplate(dataSource), translator, properties.query().limits());
    }

    /**
     * The migrations of the semantic model, when the application uses Spring Boot's Flyway: they run after the
     * application's own migrations, through the same data source (ADR-23).
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.flyway.autoconfigure.FlywayMigrationInitializer")
    @ConditionalOnProperty(name = "semantic-graph.migrations.enabled", havingValue = "true", matchIfMissing = true)
    static class MigrationConfiguration {
        /**
         * @param dataSource           the application's data source
         * @param properties           the settings
         * @param resourceLoader       the application's resource loader
         * @param applicationMigrations the application's own Flyway migrations, which run first
         * @return the migrations of the semantic model, applied at start
         */
        @Bean
        @ConditionalOnSingleCandidate(DataSource.class)
        InitializingBean semanticGraphMigrator(final DataSource dataSource, final SemanticGraphProperties properties,
                final ResourceLoader resourceLoader,
                final ObjectProvider<FlywayMigrationInitializer> applicationMigrations, final Environment environment,
                final ObjectProvider<SemanticModel> model, final ObjectProvider<SqlDatabase> database) {
            return () -> {
                applicationMigrations.ifAvailable(initializer -> { });
                if (resourceLoader.getClassLoader().getResource("db/migration/semanticgraph") == null) {
                    return;
                }
                final Optional<String> schema = properties.schema().isBlank() ? Optional.empty()
                        : Optional.of(properties.schema());
                // With a migration login of its own, the migrations run as it, as Spring Boot's Flyway does, and the
                // application's login keeps only inserts and reads of the append-only aggregates (ADR-43).
                final String migrationUser = environment.getProperty("spring.flyway.user", "");
                final String applicationUser = environment.getProperty("spring.datasource.username", "");
                if (migrationUser.isBlank() || migrationUser.equals(applicationUser)) {
                    SemanticGraphMigrations.apply(dataSource, schema, resourceLoader.getClassLoader());
                    return;
                }
                final DataSource migrationLogin = new DriverManagerDataSource(environment.getProperty(
                        "spring.flyway.url", environment.getProperty("spring.datasource.url", "")), migrationUser,
                        environment.getProperty("spring.flyway.password", ""));
                SemanticGraphMigrations.apply(migrationLogin, schema, resourceLoader.getClassLoader());
                SemanticGraphMigrations.grantAppendOnly(migrationLogin, applicationUser, model.getObject(),
                        database.getObject(), schema);
            };
        }
    }

    /** The Hibernate settings for SQL Gateway Composer, when the application uses Hibernate with Spring Boot. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({ HibernatePropertiesCustomizer.class, org.hibernate.resource.jdbc.spi.StatementInspector.class })
    static class HibernateSettings {
        /**
         * @param model       the semantic model
         * @param environment the application's environment, with {@code spring.datasource.url}
         * @return the customizer that adds the dialect and the statement inspector
         */
        @Bean
        // [impl -> dsn~spring-boot-auto-configuration~1]
        HibernatePropertiesCustomizer semanticGraphHibernatePropertiesCustomizer(final SemanticModel model,
                final Environment environment) {
            return properties -> SemanticGraphHibernateProperties.apply(properties,
                    environment.getProperty("spring.datasource.url"), model);
        }
    }
}
