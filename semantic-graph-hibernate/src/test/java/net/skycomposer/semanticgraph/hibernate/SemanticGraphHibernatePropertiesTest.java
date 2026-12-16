package net.skycomposer.semanticgraph.hibernate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.cfg.AvailableSettings;
import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

class SemanticGraphHibernatePropertiesTest {
    static SemanticModel orders(final boolean asynchronous) {
        final Concept product = new Concept("Product", "x.Product", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("productId", Datatype.TEXT, true), List.of(), List.of(), List.of(), false);
        final Concept order = new Concept("Order", "x.Order", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("orderId", Datatype.TEXT, true), List.of(),
                List.of(new Relationship("contains", "Product", Cardinality.MANY, "", false, false)), List.of(),
                asynchronous);
        return new SemanticModel("urn:x#", "x", List.of(order, product), List.of());
    }

    @Test
    // [utest -> dsn~postgresql-dialect-for-sgc-jdbc-urls~1]
    void choosesThePostgresqlDialectOnlyForAnSgcJdbcUrlOfPostgresql() {
        assertThat(SemanticGraphHibernateProperties.dialectFor("jdbc:sgc://gw:8765/shop"))
                .hasValue(SemanticGraphHibernateProperties.POSTGRESQL_DIALECT);
        assertThat(SemanticGraphHibernateProperties.dialectFor("JDBC:SGC://gw/shop?sslmode=require&Provider=PostgreSQL"))
                .hasValue(SemanticGraphHibernateProperties.POSTGRESQL_DIALECT);
        assertThat(SemanticGraphHibernateProperties.dialectFor("jdbc:sgc://gw/shop?provider=iceberg")).isEmpty();
        assertThat(SemanticGraphHibernateProperties.dialectFor("jdbc:postgresql://db/shop")).isEmpty();
        assertThat(SemanticGraphHibernateProperties.dialectFor(null)).isEmpty();
    }

    @Test
    // [utest -> dsn~postgresql-dialect-for-sgc-jdbc-urls~1]
    void keepsTheSettingsTheApplicationGaveItself() {
        final Map<String, Object> properties = new HashMap<>(Map.of(AvailableSettings.DIALECT, "my.Dialect"));

        SemanticGraphHibernateProperties.apply(properties, "jdbc:sgc://gw/shop", orders(false));

        assertThat(properties).containsExactly(Map.entry(AvailableSettings.DIALECT, "my.Dialect"));
    }

    @Test
    // [utest -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    void marksTheWritesOfTheAggregateAndItsLinkTables() {
        final SemanticGraphStatementInspector inspector = new SemanticGraphStatementInspector(orders(true));

        assertThat(SemanticGraphStatementInspector.asynchronousTables(orders(true)))
                .containsExactlyInAnyOrder("order", "order_contains");
        assertThat(inspector.inspect("insert into order_contains (source_id, target_id) values (?, ?)"))
                .startsWith("/* sgc: async */ insert");
        assertThat(inspector.inspect("delete from sales.\"order\" where order_id=?")).startsWith("/* sgc: async */ ");
        assertThat(inspector.inspect("/* update x.Order */ update \"order\" set total=?"))
                .startsWith("/* sgc: async */ /* update x.Order */");
        assertThat(inspector.inspect("/* sgc: sync */ update \"order\" set total=?")).startsWith("/* sgc: sync */");
        assertThat(inspector.inspect("update product set title=?")).isEqualTo("update product set title=?");
        assertThat(inspector.inspect("select * from \"order\"")).isEqualTo("select * from \"order\"");
    }
}
