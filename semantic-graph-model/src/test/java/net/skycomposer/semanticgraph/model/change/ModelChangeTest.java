package net.skycomposer.semanticgraph.model.change;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddAttribute;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddConcept;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddRelationship;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.CopyValues;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.Deprecate;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.MakeOptional;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.RemoveAttribute;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.RemoveRelationship;

// [utest -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
class ModelChangeTest {
    private static final Attribute ID = new Attribute("customerId", Datatype.TEXT, true);
    private static final Attribute NAME = new Attribute("name", Datatype.TEXT, false);
    private static final Relationship OWNS = new Relationship("owns", "Account", Cardinality.MANY, "", false, false);
    private static final Concept ACCOUNT = new Concept("Account", "x.Account", ConceptKind.AGGREGATE, "", "", List.of(),
            new Attribute("accountId", Datatype.TEXT, true), List.of(), List.of(), List.of(), false);

    @Test
    void anEqualModelIsUnchanged() {
        final ModelChange change = ModelChange.between(model(customer(List.of(NAME), List.of())),
                model(customer(List.of(NAME), List.of())));

        assertThat(change.kind()).isEqualTo(ChangeKind.UNCHANGED);
        assertThat(change.steps()).isEmpty();
        assertThat(change.safe()).isTrue();
    }

    @Test
    void additionsAndARelaxationAreCompatible() {
        final Attribute required = new Attribute("email", Datatype.TEXT, true);
        final Relationship oneOptional = new Relationship("prefers", "Account", Cardinality.OPTIONAL, "", false,
                false);
        final Concept taxonomy = new Concept("Vip", "x.Vip", ConceptKind.CONCEPT, "", "", List.of("Customer"), null,
                List.of(), List.of(), List.of(), false);
        final ModelChange change = ModelChange.between(model(customer(List.of(required), List.of())),
                model(customer(List.of(new Attribute("email", Datatype.TEXT, false), NAME), List.of(OWNS,
                        oneOptional)), taxonomy));

        assertThat(change.kind()).isEqualTo(ChangeKind.COMPATIBLE);
        assertThat(change.safe()).isTrue();
        assertThat(change.steps()).extracting(step -> step.getClass().getSimpleName()).containsExactly(
                "AddAttribute", "AddRelationship", "AddRelationship", "AddConcept", "MakeOptional");
        final Concept customer = change.next().requireConcept("Customer");
        assertThat(change.steps().get(0)).isEqualTo(new AddAttribute(customer, NAME));
        assertThat(change.steps().get(1)).isEqualTo(new AddRelationship(customer, OWNS));
        assertThat(change.steps().get(3)).isEqualTo(new AddConcept(taxonomy));
        assertThat(change.steps().get(4)).isEqualTo(new MakeOptional(customer, new Attribute("email", Datatype.TEXT,
                false)));
    }

    @Test
    void aDeprecationWithAnAttributeSuccessorCopiesItsValuesOnce() {
        final Attribute deprecated = new Attribute("name", Datatype.TEXT, false, "2", "fullName");
        final Attribute fullName = new Attribute("fullName", Datatype.TEXT, false);
        final SemanticModel second = model(customer(List.of(deprecated, fullName), List.of()));
        final ModelChange change = ModelChange.between(model(customer(List.of(NAME), List.of())), second);

        assertThat(change.kind()).isEqualTo(ChangeKind.COMPATIBLE);
        final Concept customer = second.requireConcept("Customer");
        assertThat(change.steps()).containsExactly(new AddAttribute(customer, fullName),
                new Deprecate(customer, "name", "2"), new CopyValues(customer, deprecated, fullName));

        assertThat(ModelChange.between(second, second).steps()).isEmpty();
    }

    @Test
    // [utest -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
    void refusesCopiedValuesInAnAppendOnlyAggregateAndMakingAnAggregateAppendOnly() {
        final Attribute deprecated = new Attribute("name", Datatype.TEXT, false, "2", "fullName");
        final Attribute fullName = new Attribute("fullName", Datatype.TEXT, false);
        final Concept released = customer(List.of(NAME), List.of());
        final Concept appendOnly = appendOnly(released);

        assertThat(ModelChange.between(model(appendOnly), model(appendOnly(customer(List.of(deprecated, fullName),
                List.of())))).refused()).singleElement().asString().startsWith("E-SGR-MIG-8:").contains(
                        "Customer.name", "Keep the stored rows as they are");
        assertThat(ModelChange.between(model(released), model(appendOnly)).refused()).singleElement().asString()
                .startsWith("E-SGR-MIG-3:").contains("AGGREGATE (append only)");
    }

    private static Concept appendOnly(final Concept concept) {
        return new Concept(concept.name(), concept.javaType(), concept.kind(), concept.label(), concept.definition(),
                concept.broader(), concept.identity(), concept.attributes(), concept.relations(), concept.rules(),
                concept.asynchronousWrites(), concept.version(), true);
    }

    @Test
    void aDeprecationOfARelationshipOrWithARelationshipSuccessorCopiesNothing() {
        final Relationship deprecatedOwns = new Relationship("owns", "Account", Cardinality.MANY, "", false, false,
                "2", "holds");
        final Relationship holds = new Relationship("holds", "Account", Cardinality.MANY, "", false, false);
        final Attribute deprecatedName = new Attribute("name", Datatype.TEXT, false, "2", "holds");
        final ModelChange change = ModelChange.between(model(customer(List.of(NAME), List.of(OWNS))),
                model(customer(List.of(deprecatedName), List.of(deprecatedOwns, holds))));

        assertThat(change.safe()).isTrue();
        assertThat(change.steps()).hasSize(3).noneMatch(CopyValues.class::isInstance)
                .filteredOn(Deprecate.class::isInstance).hasSize(2);
    }

    @Test
    void removingDeprecatedMembersIsBreaking() {
        final Attribute deprecated = new Attribute("name", Datatype.TEXT, false, "2", "");
        final Relationship deprecatedOwns = new Relationship("owns", "Account", Cardinality.MANY, "", false, false,
                "2", "");
        final SemanticModel previous = model(customer(List.of(deprecated), List.of(deprecatedOwns)));
        final ModelChange change = ModelChange.between(previous, model(customer(List.of(), List.of())));

        assertThat(change.kind()).isEqualTo(ChangeKind.BREAKING);
        final Concept before = previous.requireConcept("Customer");
        assertThat(change.steps()).containsExactly(new RemoveAttribute(before, deprecated),
                new RemoveRelationship(before, deprecatedOwns));
    }

    @Test
    void refusesRemovalsOfWhatWasNotDeprecated() {
        final ModelChange change = ModelChange.between(model(customer(List.of(NAME), List.of(OWNS))),
                model(ACCOUNT));

        assertThat(change.refused()).hasSize(1).first().asString().startsWith("E-SGR-MIG-2:").contains("Customer");

        final ModelChange members = ModelChange.between(model(customer(List.of(NAME), List.of(OWNS))),
                model(customer(List.of(), List.of())));
        assertThat(members.safe()).isFalse();
        assertThat(members.refused()).hasSize(2).allSatisfy(refused -> assertThat(refused).startsWith("E-SGR-MIG-1:")
                .contains("which the released model has not deprecated", "forRemoval = true"));
        assertThat(members.refused().get(0)).contains("Customer.name");
        assertThat(members.refused().get(1)).contains("Customer.owns");
    }

    @Test
    void refusesChangesOfKindIdentityDatatypeAndRelationship() {
        final Concept valueObject = new Concept("Customer", "x.Customer", ConceptKind.VALUE_OBJECT, "", "", List.of(),
                null, List.of(NAME), List.of(), List.of(), false);
        assertThat(ModelChange.between(model(customer(List.of(NAME), List.of())), model(valueObject)).refused())
                .singleElement().asString().startsWith("E-SGR-MIG-3:").contains("VALUE_OBJECT", "AGGREGATE");

        final Concept otherIdentity = new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(),
                new Attribute("customerId", Datatype.UUID, true), List.of(NAME), List.of(), List.of(), false);
        assertThat(ModelChange.between(model(customer(List.of(NAME), List.of())), model(otherIdentity)).refused())
                .singleElement().asString().startsWith("E-SGR-MIG-3:").contains("customerId TEXT", "customerId UUID");

        assertThat(ModelChange.between(model(customer(List.of(NAME), List.of())), model(customer(List.of(
                new Attribute("name", Datatype.INTEGER, false)), List.of()))).refused()).singleElement().asString()
                .startsWith("E-SGR-MIG-3:").contains("Customer.name", "TEXT", "INTEGER", "replacedBy");

        assertThat(ModelChange.between(model(customer(List.of(), List.of(OWNS))), model(customer(List.of(),
                List.of(new Relationship("owns", "Account", Cardinality.OPTIONAL, "", false, false))))).refused())
                .singleElement().asString().startsWith("E-SGR-MIG-3:").contains("MANY Account", "OPTIONAL Account");
    }

    @Test
    void refusesWhatTheStoredRowsCannotSatisfy() {
        final ModelChange added = ModelChange.between(model(customer(List.of(), List.of())), model(customer(List.of(
                new Attribute("email", Datatype.TEXT, true)), List.of(new Relationship("home", "Account",
                        Cardinality.ONE, "", false, false)))));
        assertThat(added.refused()).hasSize(2).allSatisfy(refused -> assertThat(refused).startsWith("E-SGR-MIG-4:"));
        assertThat(added.refused().get(0)).contains("Customer.email", "Add it as optional");
        assertThat(added.refused().get(1)).contains("Customer.home", "OPTIONAL");

        assertThat(ModelChange.between(model(customer(List.of(NAME), List.of())), model(customer(List.of(
                new Attribute("name", Datatype.TEXT, true)), List.of()))).refused()).singleElement().asString()
                .startsWith("E-SGR-MIG-4:").contains("makes the attribute Customer.name required");
    }

    @Test
    void aValueObjectTakesRequiredMembersItHasNoRowsFor() {
        final Concept address = new Concept("Address", "x.Address", ConceptKind.VALUE_OBJECT, "", "", List.of(), null,
                List.of(), List.of(), List.of(), false);
        final Concept stricter = new Concept("Address", "x.Address", ConceptKind.VALUE_OBJECT, "", "", List.of(), null,
                List.of(new Attribute("city", Datatype.TEXT, true)), List.of(), List.of(), false);

        assertThat(ModelChange.between(model(address), model(stricter)).safe()).isTrue();
    }

    @Test
    void refusesASuccessorTheConceptDoesNotHave() {
        final ModelChange change = ModelChange.between(model(customer(List.of(NAME), List.of())), model(customer(
                List.of(new Attribute("name", Datatype.TEXT, false, "2", "fullName")), List.of())));

        assertThat(change.refused()).singleElement().asString().startsWith("E-SGR-MIG-5:").contains("Customer.name",
                "fullName");
    }

    @Test
    void computesTheNextVersionFromTheKind() {
        final ModelVersion version = ModelVersion.parse("1.4");

        assertThat(version.next(ChangeKind.UNCHANGED)).isEqualTo(version);
        assertThat(version.next(ChangeKind.COMPATIBLE)).hasToString("1.5");
        assertThat(version.next(ChangeKind.BREAKING)).hasToString("2.0");
        assertThat(ModelVersion.FIRST).isLessThan(version).hasToString("1.0");
        assertThat(ModelVersion.parse("2.0")).isGreaterThan(ModelVersion.parse("1.10"));
        assertThatIllegalArgumentException().isThrownBy(() -> ModelVersion.parse("v1"));
        assertThatIllegalArgumentException().isThrownBy(() -> new ModelVersion(0, 1));
    }

    // [utest -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
    @Test
    void addingTheVersionOfAReleasedAggregateIsCompatibleThoughItIsRequired() {
        final Attribute version = new Attribute("version", Datatype.BIGINT, true);
        final Concept versioned = new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(), ID,
                List.of(NAME, version), List.of(), List.of(), true, "version");

        final ModelChange change = ModelChange.between(model(customer(List.of(NAME), List.of())), model(versioned));

        assertThat(change.refused()).isEmpty();
        assertThat(change.kind()).isEqualTo(ChangeKind.COMPATIBLE);
        assertThat(ModelChange.between(model(customer(List.of(NAME), List.of())), model(customer(List.of(NAME,
                version), List.of()))).refused()).singleElement().asString().startsWith("E-SGR-MIG-4");
    }

    private static Concept customer(final List<Attribute> attributes, final List<Relationship> relations) {
        return new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "", List.of(), ID, attributes,
                relations, List.of(), false);
    }

    private static SemanticModel model(final Concept... concepts) {
        final List<Concept> all = new java.util.ArrayList<>(List.of(concepts));
        if (all.stream().noneMatch(concept -> concept.name().equals("Account"))) {
            all.add(0, ACCOUNT);
        }
        return new SemanticModel("urn:x#", "x", all, List.of());
    }
}
