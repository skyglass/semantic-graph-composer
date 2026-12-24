package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.BusinessRule;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

class SemanticTraceTest {
    private static final Path MODEL = Path.of("doc/model.md");

    // [utest -> dsn~one-openfasttrace-trace~1]
    @Test
    void reportsEveryMemberRelationshipAndRuleMissingOnEitherSide() {
        final DomainModel.ConceptRow row = new DomainModel.ConceptRow("Invoice", DomainModel.Kind.AGGREGATE, false,
                false, Optional.of(field("invoiceId")), List.of(field("total"), field("version")), List.of(
                        new DomainModel.RelationshipCell("billedTo", DomainModel.Multiplicity.ONE, "Customer", "", false,
                                false, "", "")), List.of(), "", 7);
        final DomainModel model = new DomainModel(MODEL, Optional.empty(), "", List.of(row), List.of(
                new DomainModel.RuleRow("dom~invoice-total-positive~1", "Invoice", "positive", 12)), List.of());
        final Concept compiled = new Concept("Invoice", "billing.Invoice", ConceptKind.AGGREGATE, "Invoice", "",
                List.of(), text("invoiceId"), List.of(text("discount")), List.of(new Relationship("paidBy", "Customer",
                        Cardinality.ONE, "", false, false, "", "")), List.of(new BusinessRule("dom~other~1", "other")),
                false, "version", false);
        final List<String> problems = SemanticTrace.compare(List.of(model), new SemanticModel("urn:x#", "x", List.of(
                compiled, new Concept("Refund", "billing.Refund", ConceptKind.VALUE_OBJECT, "Refund", "", List.of(), null,
                        List.of(), List.of(), List.of(), false, "", false)), List.of()));
        assertThat(problems).anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-9", "doc/model.md:7", "member total"))
                .anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-10", "billing.Invoice", "member discount"))
                .anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-9", "relationship billedTo"))
                .anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-10", "relationship paidBy"))
                .anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-9", "rule dom~invoice-total-positive~1"))
                .anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-10", "rule dom~other~1"))
                .anySatisfy(p -> assertThat(p).contains("E-SGR-GEN-10", "billing.Refund", "concept Refund"))
                .noneSatisfy(p -> assertThat(p).contains("member version"));
    }

    // [utest -> dsn~one-openfasttrace-trace~1]
    @Test
    void checksTheGrammarAndTheImplementedRowsOfACodeMapping(@TempDir final Path root) throws IOException {
        Files.createDirectories(root.resolve("semantic-graph-billing/src/main/java/billing/owl"));
        Files.writeString(root.resolve("semantic-graph-billing/src/main/java/billing/owl/TurtleWriter.java"), "");
        Files.createDirectories(root.resolve("semantic-graph-billing/src/test/java/billing"));
        Files.writeString(root.resolve("semantic-graph-billing/src/test/java/billing/LedgerTest.java"), "");
        Files.createDirectories(root.resolve("semantic-graph-billing/src/main/helm/chart"));
        final Path model = root.resolve("model.md");
        Files.writeString(model, String.join("\n", "# Billing", "", "## Code Mapping", "",
                "| Domain element | Java | Module | Status |", "|---|---|---|---|",
                "| Writer | `owl.TurtleWriter`, `@TurtleWriter(strict = true)`, `TurtleWriter#write`; tests `LedgerTest` | `semantic-graph-billing` | IMPLEMENTED (GH-1) |",
                "| Chart | `semantic-graph-billing/src/main/helm/chart`, `semantic-graph-billing/src/main/helm/gone` | semantic-graph-billing | IMPLEMENTED |",
                "| Ledger | `Ledger` | `semantic-graph-billing` | IMPLEMENTED |",
                "| Later | `Nowhere` | planned | PLANNED |",
                "| Odd | `<release>-gate` | `semantic-graph-billing` | IMPLEMENTED |",
                "| Wrong | `Ledger` | `semantic-graph-billing` | DONE |", "", "## Next", "| not | a | mapping | row |", ""));
        assertThat(SemanticTrace.codeMapping(model, Path.of("model.md"), root)).satisfiesExactly(
                p -> assertThat(p).contains("E-SGR-GEN-12", "model.md:8", "helm/gone"),
                p -> assertThat(p).contains("E-SGR-GEN-12", "model.md:9", "type Ledger", "semantic-graph-billing"),
                p -> assertThat(p).contains("E-SGR-GEN-11", "model.md:11", "<release>-gate"),
                p -> assertThat(p).contains("E-SGR-GEN-11", "model.md:12", "status 'DONE'"));
    }

    @Test
    void refusesAMappingWithAnotherHeader(@TempDir final Path root) throws IOException {
        final Path model = root.resolve("model.md");
        Files.writeString(model, "## Code Mapping\n\n| Element | Class |\n|---|---|\n| A | `B` |\n");
        assertThat(SemanticTrace.codeMapping(model, Path.of("model.md"), root)).singleElement().asString()
                .contains("E-SGR-GEN-11", "header");
    }

    /** The library's own bounded contexts: every implemented row of their Code Mappings names what exists. */
    // [utest -> dsn~one-openfasttrace-trace~1]
    @Test
    void everyImplementedRowOfTheLibrarysContextsNamesWhatExists() throws IOException {
        final Path root = Path.of("..").toAbsolutePath().normalize();
        final List<Path> models;
        try (Stream<Path> contexts = Files.list(root.resolve("doc/design/domain"))) {
            models = contexts.map(context -> context.resolve("model.md")).filter(Files::isRegularFile).sorted()
                    .toList();
        }
        assertThat(models).as("the contexts' domain models").hasSizeGreaterThanOrEqualTo(6);
        assertThat(models.stream().flatMap(model -> SemanticTrace.codeMapping(model, root.relativize(model), root)
                .stream())).isEmpty();
    }

    private static DomainModel.Field field(final String name) {
        return new DomainModel.Field(name, "TEXT", false, "", "");
    }

    private static Attribute text(final String name) {
        return new Attribute(name, Datatype.TEXT, false, "", "", List.of(), List.of());
    }
}
