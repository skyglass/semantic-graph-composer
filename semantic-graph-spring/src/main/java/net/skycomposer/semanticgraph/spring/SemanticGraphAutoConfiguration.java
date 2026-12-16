package net.skycomposer.semanticgraph.spring;

import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;

import net.skycomposer.semanticgraph.hibernate.SemanticGraphHibernateProperties;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.sql.PostgresqlDialect;
import net.skycomposer.semanticgraph.translator.sql.SqlDialect;

/**
 * Configures the semantic graph composer in a Spring Boot application (ADR-11): the semantic model the build put on
 * the class path, the SQL dialect (PostgreSQL), the translator, the template on the application's data source, and,
 * with Hibernate, the settings for SQL Gateway Composer. Every bean gives way to one the application defines.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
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

    /** @return the SQL dialect of the database behind the gateway */
    @Bean
    @ConditionalOnMissingBean
    public SqlDialect semanticGraphSqlDialect() {
        return new PostgresqlDialect();
    }

    /**
     * @param model      the semantic model
     * @param dialect    the SQL dialect
     * @param properties the settings
     * @return the translator of the semantic model
     */
    @Bean
    @ConditionalOnMissingBean
    public SemanticGraphTranslator semanticGraphTranslator(final SemanticModel model, final SqlDialect dialect,
            final SemanticGraphProperties properties) {
        return new SemanticGraphTranslator(model, dialect,
                properties.schema().isBlank() ? Optional.empty() : Optional.of(properties.schema()),
                properties.graph());
    }

    /**
     * @param dataSource the application's data source
     * @param translator the translator
     * @return the template that runs semantic queries through the data source
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnSingleCandidate(DataSource.class)
    public SemanticGraphTemplate semanticGraphTemplate(final DataSource dataSource,
            final SemanticGraphTranslator translator) {
        return new SemanticGraphTemplate(new JdbcTemplate(dataSource), translator);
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
