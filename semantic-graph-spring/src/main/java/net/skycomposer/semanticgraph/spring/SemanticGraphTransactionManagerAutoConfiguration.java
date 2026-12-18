package net.skycomposer.semanticgraph.spring;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.TransactionManager;

/**
 * Provides the {@link SemanticGraphTransactionManager} on the application's data source in place of Spring Boot's JDBC
 * transaction manager. It runs after JPA's, so an application with JPA keeps its own transaction manager, and gives way
 * to any transaction manager the application defines.
 */
@AutoConfiguration(afterName = { "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration" },
        beforeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration")
public class SemanticGraphTransactionManagerAutoConfiguration {
    /**
     * @param dataSource the application's data source
     * @return the transaction manager that answers a refused commit with the library's error
     */
    @Bean
    @ConditionalOnMissingBean(TransactionManager.class)
    @ConditionalOnSingleCandidate(DataSource.class)
    public SemanticGraphTransactionManager transactionManager(final DataSource dataSource) {
        return new SemanticGraphTransactionManager(dataSource);
    }
}
