package net.skycomposer.semanticgraph.coveragemap;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.coveragemap.AffectedTests.Coverage;
import net.skycomposer.semanticgraph.coveragemap.AffectedTests.Selection;

// [utest -> dsn~select-the-tests-through-the-gateway-by-recorded-coverage~1]
class AffectedTestsTest {
    private static final String PACKAGE = "net.skycomposer.semanticgraph.";
    private static final String SCHEMA = PACKAGE + "gateway.migration.SchemaThroughTheGatewayCucumberIT";
    private static final String REPOSITORY = PACKAGE + "gateway.repository.AggregateRepositoryThroughTheGatewayCucumberIT";
    private static final String IDEMPOTENT = PACKAGE + "gateway.repository.IdempotentWritesThroughTheGatewayCucumberIT";
    private static final String MONEY = "net.skycomposer.moneytrail.gateway.FollowTheMoneyCucumberIT";
    private static final Map<String, Coverage> GATEWAY = Map.of(
            SCHEMA, new Coverage(24, Set.of(PACKAGE + "sql.postgresql.PostgresqlDatabase", PACKAGE + "model.SemanticModel")),
            REPOSITORY, new Coverage(23, Set.of(PACKAGE + "translator.SqlQueryTranslator",
                    PACKAGE + "translator.SqlQueryTranslator$Join", PACKAGE + "model.SemanticModel")),
            IDEMPOTENT, new Coverage(20, Set.of(PACKAGE + "spring.SemanticGraphRepositories")));
    private static final Map<String, Coverage> DEMO = Map.of(MONEY, new Coverage(130,
            Set.of(PACKAGE + "spring.SemanticGraphRepositories")));
    private static final Map<String, List<String>> SUITES = Map.of(SCHEMA,
            List.of("doc/design/domain/persistence/requirements/apply-the-relational-schema-through-the-gateway"));

    @Test
    void aChangeOfOneTranslatorClassRunsOnlyTheTestsThatRanIt() {
        final Selection selection = AffectedTests.select(List.of(
                "semantic-graph-translator/src/main/java/net/skycomposer/semanticgraph/translator/SqlQueryTranslator.java",
                "semantic-graph-translator/src/test/java/net/skycomposer/semanticgraph/translator/SqlQueryTranslatorTest.java"),
                GATEWAY, DEMO, SUITES);

        assertThat(selection.everything()).isFalse();
        assertThat(selection.chosen()).containsExactly(REPOSITORY);
        assertThat(selection.demo()).isFalse();
        assertThat(selection.skipped()).containsExactlyInAnyOrder(SCHEMA, IDEMPOTENT, MONEY);
        assertThat(selection.saved()).isEqualTo(24 + 20 + 130);
    }

    @Test
    void aChangeOfAClassTheDemoRanRunsTheDemo() {
        final Selection selection = AffectedTests.select(List.of(
                "semantic-graph-spring/src/main/java/net/skycomposer/semanticgraph/spring/SemanticGraphRepositories.java"),
                GATEWAY, DEMO, SUITES);

        assertThat(selection.chosen()).containsExactly(IDEMPOTENT);
        assertThat(selection.demo()).isTrue();
    }

    @Test
    void aChangeOfAStepClassRunsItsSuite() {
        final Selection selection = AffectedTests.select(List.of("semantic-graph-gateway-it/src/test/java/net/skycomposer/"
                + "semanticgraph/gateway/repository/RepositoryThroughTheGatewaySteps.java"), GATEWAY, DEMO, SUITES);

        assertThat(selection.chosen()).containsExactly(REPOSITORY, IDEMPOTENT);
    }

    @Test
    void aChangedScenarioRunsTheSuiteOfItsDirectory() {
        final Selection selection = AffectedTests.select(List.of("doc/design/domain/persistence/requirements/apply-the-"
                + "relational-schema-through-the-gateway/relational-schema-migrator/scenarios.feature", "doc/PLAN.md"),
                GATEWAY, DEMO, SUITES);

        assertThat(selection.chosen()).containsExactly(SCHEMA);
    }

    @Test
    void runsEverythingWhenUnsure() {
        assertThat(AffectedTests.select(List.of("x.md"), Map.of(), DEMO, SUITES).reason()).isEqualTo("no coverage map");
        assertThat(AffectedTests.select(List.of("parent/pom.xml"), GATEWAY, DEMO, SUITES).reason())
                .startsWith("a file outside the selection changed");
        assertThat(AffectedTests.select(List.of("semantic-graph-test-gateway/src/main/java/net/skycomposer/semanticgraph/"
                + "test/gateway/GatewayEnvironment.java"), GATEWAY, DEMO, SUITES).reason()).startsWith("a test kit changed");
        assertThat(AffectedTests.select(List.of("semantic-graph-processor/src/main/java/net/skycomposer/semanticgraph/"
                + "processor/SemanticModelProcessor.java"), GATEWAY, DEMO, SUITES).reason())
                .startsWith("no test through the gateway is known to run");
        assertThat(AffectedTests.select(List.of("semantic-graph-gateway-it/src/test/java/net/skycomposer/semanticgraph/"
                + "gateway/other/Helper.java"), GATEWAY, DEMO, SUITES).reason()).startsWith("a test class of no suite");
    }

    @Test
    void aChangeOfTheDemoRunsTheDemoAlone() {
        final Selection selection = AffectedTests.select(List.of("semantic-graph-demo/src/main/java/net/skycomposer/"
                + "moneytrail/service/Bank.java"), GATEWAY, DEMO, SUITES);

        assertThat(selection.everything()).isFalse();
        assertThat(selection.chosen()).isEmpty();
        assertThat(selection.demo()).isTrue();
    }

    @Test
    void readsTheMapAFullRunWrote(@TempDir final Path map) throws IOException {
        CoverageMapListener.write(map, SCHEMA, 24.04, Set.of(PACKAGE + "model.SemanticModel"));
        CoverageMapListener.write(map, IDEMPOTENT, 1.5, Set.of());

        assertThat(AffectedTests.read(map)).containsExactlyInAnyOrderEntriesOf(Map.of(
                SCHEMA, new Coverage(24.0, Set.of(PACKAGE + "model.SemanticModel")), IDEMPOTENT, new Coverage(1.5, Set.of())));
        assertThat(AffectedTests.read(map.resolve("missing"))).isEmpty();
    }

    @Test
    void findsTheScenarioDirectoriesOfEachSuite(@TempDir final Path root) throws IOException {
        final Path suite = root.resolve("semantic-graph-gateway-it/src/test/java/a/b/SchemaCucumberIT.java");
        Files.createDirectories(suite.getParent());
        Files.writeString(suite, "@SelectDirectories(\"../doc/design/domain/persistence/requirements/apply\")\nclass X {}");
        Files.writeString(suite.resolveSibling("PlainIT.java"), "class Y {}");

        assertThat(AffectedTests.suites(root)).containsExactlyEntriesOf(Map.of("a.b.SchemaCucumberIT",
                List.of("doc/design/domain/persistence/requirements/apply")));
    }
}
