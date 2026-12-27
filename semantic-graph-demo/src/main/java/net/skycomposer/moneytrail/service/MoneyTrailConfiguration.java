package net.skycomposer.moneytrail.service;

import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import net.skycomposer.moneytrail.Account;
import net.skycomposer.moneytrail.Customer;
import net.skycomposer.moneytrail.Transfer;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.spring.SemanticGraphMigrations;
import net.skycomposer.semanticgraph.spring.SemanticGraphProperties;
import net.skycomposer.semanticgraph.spring.SemanticGraphRepositories;
import net.skycomposer.semanticgraph.spring.SemanticGraphTemplate;
import net.skycomposer.semanticgraph.spring.SemanticGraphTransactionManager;
import net.skycomposer.semanticgraph.sql.spi.SqlDatabase;

/**
 * Wires one release of Money Trail: its released semantic model replaces the one on the class path, its migrations up
 * to its own Flyway version run through the gateway before the service is ready, and its repositories guard the
 * versions of the aggregates they save.
 */
@Configuration(proxyBeanMethods = false)
public class MoneyTrailConfiguration {
    /**
     * @param properties the service's settings
     * @return the release this instance runs
     */
    @Bean
    public MoneyTrailRelease moneyTrailRelease(final MoneyTrailProperties properties) {
        return MoneyTrailRelease.of(properties.release());
    }

    /**
     * @param release the release this instance runs
     * @return its semantic model, which the library's translator and template use
     */
    @Bean
    public SemanticModel semanticModel(final MoneyTrailRelease release) {
        return release.model();
    }

    /**
     * Applies the release's migrations through the gateway and creates the property graph; another instance of the
     * same release, or of an earlier one, changes nothing (ADR-23).
     *
     * @param dataSource the service's data source, through the gateway
     * @param release    the release this instance runs
     * @param properties the library's settings
     * @param template   the semantic graph template
     * @return the release, migrated
     */
    @Bean
    public MigratedRelease migratedRelease(final DataSource dataSource, final MoneyTrailRelease release,
            final SemanticGraphProperties properties, final SemanticGraphTemplate template) {
        final int applied = SemanticGraphMigrations.apply(dataSource, schema(properties),
                MoneyTrailConfiguration.class.getClassLoader(), Optional.of(release.lastMigration())).migrationsExecuted;
        template.createGraphSchema();
        return new MigratedRelease(release.release(), applied);
    }

    /**
     * @param dataSource the service's data source, through the gateway's PostgreSQL protocol
     * @param migrated   the release, migrated before the first save
     * @param release    the release this instance runs
     * @param database   the SQL module of the database
     * @param properties the library's settings
     * @param template   the semantic graph template
     * @return the bank
     */
    @Bean
    public Bank bank(final DataSource dataSource, final MigratedRelease migrated, final MoneyTrailRelease release,
            final SqlDatabase database, final SemanticGraphProperties properties, final SemanticGraphTemplate template) {
        final SemanticGraphRepositories repositories = new SemanticGraphRepositories(dataSource, release.model(),
                database, schema(properties), Account.class, Customer.class, Transfer.class)
                .schemaGeneration(release.schemaGeneration()).deadline(properties.async().deadline())
                // The gateway or the database's own driver, told by the JDBC URL alone (ADR-53).
                .connection(properties.connection());
        // A stale booking is refused when the gateway applies it (ADR-35); on the database, at the save.
        repositories.guardVersions();
        return new Bank(release, repositories, new TransactionTemplate(new SemanticGraphTransactionManager(dataSource)),
                template, new JdbcTemplate(dataSource), schema(properties));
    }

    private static Optional<String> schema(final SemanticGraphProperties properties) {
        return properties.schema().isBlank() ? Optional.empty() : Optional.of(properties.schema());
    }

    /**
     * The release once its migrations ran.
     *
     * @param release the release
     * @param applied the migrations this start applied; 0 when another instance applied them before
     */
    public record MigratedRelease(String release, int applied) {
    }
}
