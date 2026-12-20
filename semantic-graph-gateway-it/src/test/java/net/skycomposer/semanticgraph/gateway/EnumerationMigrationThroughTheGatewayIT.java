package net.skycomposer.semanticgraph.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChange;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;
import net.skycomposer.semanticgraph.sql.postgresql.RelationalSchemaTranslator;
import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;
import net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest;

/**
 * Removing a deprecated value of an enumeration through the gateway: the migration is refused while a stored row still
 * holds the value, and applies once none does (ADR-44).
 */
@SemanticGraphTest(schema = "enumeration")
class EnumerationMigrationThroughTheGatewayIT {
    // [itest -> dsn~enumerations-are-attributes-with-allowed-values~1]
    @Test
    void removesADeprecatedValueOnlyOnceNoRowHoldsIt(final TestSchema enumeration) throws SQLException {
        final SingleConnectionDataSource connection = new SingleConnectionDataSource(enumeration.dataSource()
                .getConnection(), true);
        try {
            final JdbcTemplate jdbc = new JdbcTemplate(connection);
            final RelationalSchemaTranslator translator = new RelationalSchemaTranslator(new PostgresqlDatabase()
                    .dialect(), Optional.of(enumeration.schema()));
            final SemanticModel released = model(List.of("basic", "premium", "gold"), List.of("gold"));
            translator.translate(released).forEach(jdbc::execute);
            final String table = "\"" + enumeration.schema() + "\".\"member\"";
            jdbc.update("INSERT INTO " + table + " (member_id, tier, version) VALUES ('m-1', 'gold', 1)");
            final List<String> removal = translator.change(ModelChange.between(released, model(List.of("basic",
                    "premium"), List.of())));

            final Throwable refused = catchThrowable(() -> removal.forEach(jdbc::execute));

            assertThat(refused).hasRootCauseInstanceOf(SQLException.class);
            assertThat(((SQLException) rootCause(refused)).getSQLState()).isEqualTo("23514");
            jdbc.update("UPDATE " + table + " SET tier = 'premium' WHERE member_id = 'm-1'");
            removal.forEach(jdbc::execute);
            assertThat(catchThrowable(() -> jdbc.update("INSERT INTO " + table
                    + " (member_id, tier, version) VALUES ('m-2', 'gold', 1)"))).isNotNull();
        } finally {
            connection.destroy();
        }
    }

    private static SemanticModel model(final List<String> tiers, final List<String> deprecated) {
        return new SemanticModel("urn:x#", "x", List.of(new Concept("Member", "x.Member", ConceptKind.AGGREGATE, "",
                "", List.of(), new Attribute("memberId", Datatype.TEXT, true), List.of(new Attribute("tier",
                        Datatype.TEXT, false, "", "", tiers, deprecated), new Attribute("version", Datatype.BIGINT,
                                true)), List.of(), List.of(), false, "version")), List.of());
    }

    private static Throwable rootCause(final Throwable thrown) {
        Throwable cause = thrown;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
