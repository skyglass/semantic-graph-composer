package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ModelGeneratorTest {
    private static final String HEADER = "## Concepts\n\n| Concept | Kind | Identity | Attributes | Relationships | Broader"
            + " | Definition |\n|---|---|---|---|---|---|---|\n";

    @TempDir
    private Path project;

    // [utest -> dsn~generated-model-with-generation-gap~1]
    @Test
    void writesEveryKindDatatypeAndRelationshipAsAnnotatedBaseClasses() throws IOException {
        final ModelGenerator.Generated generated = generate("Ontology: `https://shop.example/ontology`\n\n" + HEADER
                + "| Order | aggregate, asynchronous writes | `orderId`: UUID | `placed`: DATE, required; `lines`: INTEGER;"
                + " `weight`: BIGINT; `paid`: BOOLEAN; `rate`: DOUBLE; `tags`: JSON, required | `shipTo` optional Address;"
                + " `contains` many Line, inverse partOf; `next` many Order, transitive | none | An \"order\" */ |\n"
                + "| Line | entity | `lineId`: BIGINT | none | none | none | none |\n"
                + "| Address | value object | none | `city`: TEXT | none | none | none |\n"
                + "| Gift | concept | none | none | none | Order, Line | none |\n");

        assertThat(generated.problems()).isEmpty();
        assertThat(generated.sources()).containsOnlyKeys("com/example/package-info.java", "com/example/OrderBase.java",
                "com/example/LineBase.java", "com/example/AddressBase.java", "com/example/GiftBase.java");
        assertThat(generated.sources().get("com/example/package-info.java"))
                .contains("@Ontology(namespace = \"https://shop.example/ontology\")\npackage com.example;");
        assertThat(generated.sources().get("com/example/OrderBase.java")).contains("@AsynchronousWrites",
                "/** An \"order\" * / */", "@Concept(definition = \"An \\\"order\\\" */\")",
                "protected java.util.UUID".substring(0, 0) + "protected UUID orderId;", "protected LocalDate placed;",
                "protected int lines;", "protected long weight;", "protected boolean paid;", "protected double rate;",
                "@Attribute(type = Datatype.JSON, required = true)\n    protected Map<String, Object> tags;",
                "@Relation\n    protected AddressBase shipTo;",
                "@Relation(inverse = \"partOf\")\n    protected Set<LineBase> contains;",
                "@Relation(transitive = true)\n    protected Set<OrderBase> next;");
        assertThat(generated.sources().get("com/example/LineBase.java")).contains("@DomainEntity(\"Line\")");
        assertThat(generated.sources().get("com/example/AddressBase.java")).contains("@ValueObject(\"Address\")");
        assertThat(generated.sources().get("com/example/GiftBase.java"))
                .contains("@Concept(value = \"Gift\", broader = { OrderBase.class, LineBase.class })");
    }

    // [utest -> dsn~generated-model-with-generation-gap~1]
    @Test
    void writesTheSameSourcesTwice() throws IOException {
        final String model = HEADER + "| Order | aggregate | `orderId`: TEXT | none | none | none | none |\n"
                + "\n## Events\n\n| Event | Aggregate | Version | Fields |\n|---|---|---|---|\n"
                + "| OrderPlaced | Order | 2 | `orderId`: TEXT; `placedAt`: TIMESTAMP, recording time |\n";
        assertThat(generate(model)).isEqualTo(generate(model));
        assertThat(generate(model).sources().get("com/example/OrderPlaced.java"))
                .contains("@DomainEvent(aggregate = OrderBase.class, version = 2)\npublic record OrderPlaced(String orderId, "
                        + "@RecordedAt Instant placedAt)");
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '"', value = {
        "| Order | aggregate | `orderId`: TEXT | none |;E-SGR-GEN-1;has 4 cells",
        "| order | aggregate | `orderId`: TEXT | none | none | none | none |;E-SGR-GEN-1;upper camel case",
        "| Order | aggregate | `orderId` TEXT | none | none | none | none |;E-SGR-GEN-1;is not `name`: DATATYPE",
        "| Order | aggregate | `orderId`: TEXT | none | `has` several Line | none | none |;E-SGR-GEN-1;is not `name` one",
        "| Order | aggregate | none | none | none | none | none |;E-SGR-GEN-2;names no identity",
        "| Address | value object | `id`: TEXT | none | none | none | none |;E-SGR-GEN-3;names an identity",
        "| Order | aggregate | `orderId`: STRING | none | none | none | none |;E-SGR-GEN-4;the datatype STRING",
        "| Order | aggregate | `orderId`: TEXT | none | `fills` many Basket | none | none |;E-SGR-GEN-5;Basket",
        "| Order | aggregate | `orderId`: TEXT | none | none | Purchase | none |;E-SGR-GEN-5;Purchase",
        "| Order | service | `orderId`: TEXT | none | none | none | none |;E-SGR-GEN-7;kind 'service'",
        "| Line | entity, asynchronous writes | `id`: TEXT | none | none | none | none |;E-SGR-GEN-7;kind"})
    void refusesARowWithAProblemNamingTheFileAndLine(final String rows, final String code, final String named)
            throws IOException {
        final ModelGenerator.Generated generated = generate(HEADER + rows.replace("\\n", "\n") + "\n");

        assertThat(generated.sources()).isEmpty();
        assertThat(generated.problems()).singleElement().asString().startsWith(code + ":")
                .contains("doc/model.md:", named);
    }

    @Test
    void refusesAConceptListedTwice() throws IOException {
        final ModelGenerator.Generated generated = generate(HEADER
                + "| Order | aggregate | `orderId`: TEXT | none | none | none | none |\n"
                + "| Order | entity | `id`: TEXT | none | none | none | none |\n");

        assertThat(generated.sources()).isEmpty();
        assertThat(generated.problems()).singleElement().asString().startsWith("E-SGR-GEN-6:")
                .contains("doc/model.md:6", "listed twice");
    }

    @Test
    void refusesARuleOrEventItCannotReadOrPlace() throws IOException {
        final ModelGenerator.Generated generated = generate(HEADER
                + "| Order | aggregate | `orderId`: TEXT | none | none | none | none |\n\n## Rules\n\n"
                + "* an order is never empty\n* `dom~basket-limit~1` on Basket: at most ten\n\n## Events\n\n"
                + "| Event | Aggregate | Version | Fields |\n|---|---|---|---|\n| OrderPlaced | Order | first | none |\n"
                + "| BasketFilled | Basket | 1 | `filledAt`: TIMESTAMP, recording time |\n");

        assertThat(generated.problems()).hasSize(4).anySatisfy(problem -> assertThat(problem)
                .startsWith("E-SGR-GEN-1:").contains("an order is never empty")).anySatisfy(problem -> assertThat(
                        problem).startsWith("E-SGR-GEN-1:").contains("OrderPlaced")).anySatisfy(problem -> assertThat(
                                problem).startsWith("E-SGR-GEN-5:").contains("dom~basket-limit~1", "Basket"))
                .anySatisfy(problem -> assertThat(problem).startsWith("E-SGR-GEN-5:").contains("BasketFilled"));
    }

    // [utest -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    @Test
    void writesADeprecatedMemberDeprecatedForRemovalWithItsSuccessor() throws IOException {
        final ModelGenerator.Generated generated = generate(HEADER
                + "| Account | aggregate | `accountNumber`: TEXT | `ownerName`: TEXT, deprecated since 2, replaced by"
                + " beneficialOwner; `nickname`: TEXT, required, deprecated since 3 | `beneficialOwner` optional"
                + " Account; `paidTo` many Account, inverse paidBy, deprecated since 2.1 | none | An account. |\n");

        assertThat(generated.problems()).isEmpty();
        assertThat(generated.sources().get("com/example/AccountBase.java")).contains(
                "    @Deprecated(since = \"2\", forRemoval = true)\n    @Attribute(replacedBy = \"beneficialOwner\")\n"
                        + "    protected String ownerName;",
                "    @Deprecated(since = \"3\", forRemoval = true)\n    @Attribute(required = true)\n"
                        + "    protected String nickname;",
                "@Deprecated(since = \"2.1\", forRemoval = true)\n"
                        + "    @Relation(inverse = \"paidBy\")\n    protected Set<AccountBase> paidTo;",
                "    @Relation\n    protected AccountBase beneficialOwner;");
    }

    private ModelGenerator.Generated generate(final String model) throws IOException {
        final Path file = Files.createDirectories(this.project.resolve("doc")).resolve("model.md");
        Files.writeString(file, model);
        return ModelGenerator.generate(this.project, List.of(Path.of("doc/model.md")), "com.example");
    }

    // [utest -> dsn~events-recorded-with-their-change~1]
    @Test
    void givesAnAggregateWithEventsItsRegistryAndRefusesAnEventWithoutOneRecordingTime() throws IOException {
        final String order = HEADER + "| Order | aggregate | `orderId`: TEXT | `version`: BIGINT, aggregate version | none "
                + "| none | none |\n\n## Events\n\n| Event | Aggregate | Version | Fields |\n|---|---|---|---|\n";
        final ModelGenerator.Generated generated = generate(order + "| OrderPlaced | Order | 1 | `placedAt`: TIMESTAMP, recording time |\n");
        assertThat(generated.problems()).isEmpty();
        assertThat(generated.sources().get("com/example/OrderBase.java")).contains("@RegisteredEvents\n"
                + "    protected final List<Object> registeredEvents = new ArrayList<>();",
                "protected void registerEvent(final Object event) {");

        assertThat(generate(order + "| OrderPlaced | Order | 1 | `orderId`: TEXT |\n").problems()).singleElement()
                .asString().startsWith("E-SGR-GEN-8:").contains("OrderPlaced", "0 fields");
        assertThat(generate(order + "| OrderPlaced | Order | 1 | `placedAt`: TEXT, recording time |\n").problems())
                .singleElement().asString().startsWith("E-SGR-GEN-8:").contains("no TIMESTAMP");
    }
}
