package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowMapper;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.query.PathLength;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;

/** The limits of a semantic query (follow-transitive-relationships-with-recursive-sql). */
class QueryLimitsTest {
    // [utest -> dsn~one-semantic-query-two-translations~1]
    @Test
    void refusesAQueryThatRunsPastTheStatementTimeout() {
        final JdbcTemplate jdbc = new JdbcTemplate() {
            @Override
            public <T> List<T> query(final PreparedStatementCreator creator, final RowMapper<T> mapper) {
                throw new QueryTimeoutException("canceled");
            }
        };
        final SemanticModel model = new SemanticModel("urn:test#", "test", List.of(new Concept("Account", "x.Account",
                ConceptKind.AGGREGATE, "", "", List.of(), new Attribute("accountNumber", Datatype.TEXT, true), List.of(),
                List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", true, false)), List.of(), false)),
                List.of());
        final SemanticGraphTemplate template = new SemanticGraphTemplate(jdbc, new SemanticGraphTranslator(model,
                new PostgresqlDatabase(), Optional.empty(), "g"), QueryLimits.DEFAULTS);
        assertThatThrownBy(() -> template.query(SemanticQuery.from("Account").follow("paidTo", PathLength.anyNumber())))
                .isInstanceOf(SemanticGraphException.class).hasMessageStartingWith("E-SGR-SPR-35: ")
                .hasMessageContaining("semantic-graph.query.statement-timeout");
    }

    @Test
    void takesTheDefaultsWhereNoLimitIsSet() {
        assertThat(new SemanticGraphProperties(null, null, null, null, null, null).query().limits())
                .isEqualTo(new QueryLimits(10_000, 50, Duration.ofSeconds(30)));
        assertThat(new SemanticGraphProperties.Query(5, null, Duration.ofSeconds(2)).limits())
                .isEqualTo(new QueryLimits(5, 50, Duration.ofSeconds(2)));
    }

    @Test
    void refusesALimitThatIsNotPositive() {
        assertThatThrownBy(() -> new QueryLimits(0, 50, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new QueryLimits(1, 0, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new QueryLimits(1, 1, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }
}
