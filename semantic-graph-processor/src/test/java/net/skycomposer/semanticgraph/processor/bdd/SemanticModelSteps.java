package net.skycomposer.semanticgraph.processor.bdd;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;
import net.skycomposer.semanticgraph.processor.ProcessorCompilation;
import net.skycomposer.semanticgraph.processor.ShopSources;

/**
 * The glue of {@code semantic-model-compiler} and {@code ontology-exporter}: the developer's annotated sources are built
 * with the semantic model processor, which writes the semantic model and its ontology.
 */
public class SemanticModelSteps {
    private final ShopSources sources = new ShopSources();
    private ProcessorCompilation.Result result;

    @Given("the class {string} is annotated as aggregate with identity {string} and attribute {string} of type {string}")
    public void anAggregate(final String className, final String identity, final String attribute, final String type) {
        this.sources.annotate(className, "@Aggregate");
        this.sources.member(className, "@Identity String " + identity + ";");
        this.sources.member(className, "@Attribute " + ShopSources.javaType(type) + " " + attribute + ";");
    }

    @Given("the class {string} is annotated as aggregate with identity {string} and attribute {string} of type {string} with the values {string} and {string}")
    public void anEnumeration(final String className, final String identity, final String attribute,
            final String type, final String first, final String second) {
        anEnumeration(className, identity, attribute, type, List.of(first, second));
    }

    @Given("the class {string} is annotated as aggregate with identity {string} and attribute {string} of type {string} with the values {string}, {string}, and {string}")
    public void anEnumeration(final String className, final String identity, final String attribute,
            final String type, final String first, final String second, final String third) {
        anEnumeration(className, identity, attribute, type, List.of(first, second, third));
    }

    private void anEnumeration(final String className, final String identity, final String attribute,
            final String type, final List<String> values) {
        this.sources.annotate(className, "@Aggregate");
        this.sources.member(className, "@Identity String " + identity + ";");
        this.sources.member(className, "@Attribute(values = { " + String.join(", ", values.stream()
                .map(value -> "\"" + value + "\"").toList()) + " }) " + ShopSources.javaType(type) + " " + attribute
                + ";");
    }

    @Given("the class {string} is annotated as aggregate without identity and with attribute {string} of type {string}")
    public void anAggregateWithoutIdentity(final String className, final String attribute, final String type) {
        this.sources.annotate(className, "@Aggregate");
        this.sources.member(className, "@Attribute " + ShopSources.javaType(type) + " " + attribute + ";");
    }

    @Given("the class {string} is annotated as append-only aggregate with identity {string} and a version")
    public void anAppendOnlyAggregateWithAVersion(final String className, final String identity) {
        this.sources.annotate(className, "@Aggregate(appendOnly = true)");
        this.sources.member(className, "@Identity String " + identity + ";");
        this.sources.member(className, "@AggregateVersion long version;");
    }

    @Given("{string} has the relationship {string} to many {string} with the inverse {string}")
    public void aRelationshipToMany(final String className, final String relation, final String target,
            final String inverse) {
        this.sources.member(className, "@Relation(inverse = \"" + inverse + "\") List<" + target + "> " + relation + ";");
    }

    @Given("{string} has the relationship {string} to the class {string}, which is not annotated")
    public void aRelationshipToAPlainClass(final String className, final String relation, final String target) {
        this.sources.plain(target);
        this.sources.member(className, "@Relation " + target + " " + relation + ";");
    }

    @Given("{string} has the transitive relationship {string} to one {string}")
    public void aTransitiveRelationship(final String className, final String relation, final String target) {
        this.sources.member(className, "@Relation(transitive = true) " + target + " " + relation + ";");
    }

    @Given("the class {string} is annotated as a concept narrower than {string} with the definition {string}")
    public void aNarrowerConcept(final String className, final String broader, final String definition) {
        this.sources.annotate(className, "@Concept(definition = \"" + definition + "\", broader = " + broader + ".class)");
    }

    // [at -> scn~semantic-model.semantic-model-compiler-compiles-annotated-aggregates-into-a-semantic-model~1]
    // [at -> scn~semantic-model.semantic-model-compiler-refuses-an-aggregate-without-identity~1]
    // [at -> scn~semantic-model.semantic-model-compiler-refuses-a-relationship-to-a-class-that-is-no-concept~1]
    // [at -> scn~semantic-model.semantic-model-compiler-refuses-an-append-only-aggregate-with-a-version~1]
    // [at -> scn~semantic-model.semantic-model-compiler-refuses-an-enumeration-with-a-value-twice~1]
    // [at -> scn~semantic-model.semantic-model-compiler-refuses-an-enumeration-value-that-does-not-fit-its-datatype~1]
    // [at -> scn~semantic-model.ontology-exporter-publishes-the-values-of-an-enumeration~1]
    // [at -> scn~semantic-model.ontology-exporter-publishes-concepts-attributes-and-relationships~1]
    // [at -> scn~semantic-model.ontology-exporter-publishes-the-taxonomy-of-concepts~1]
    // [at -> scn~semantic-model.ontology-exporter-publishes-a-transitive-relationship~1]
    @When("the developer builds the application")
    public void theDeveloperBuildsTheApplication() {
        this.result = ProcessorCompilation.compile(this.sources.sources());
    }

    @Then("the semantic model describes the aggregate {string} with identity {string} and attribute {string} of type {string}")
    public void theModelDescribesTheAggregate(final String name, final String identity, final String attribute,
            final String type) {
        final Concept concept = model().requireConcept(name);
        assertThat(concept.kind()).isEqualTo(ConceptKind.AGGREGATE);
        assertThat(concept.identity().name()).isEqualTo(identity);
        assertThat(concept.attribute(attribute)).hasValueSatisfying(
                found -> assertThat(found.type()).isEqualTo(Datatype.valueOf(type)));
    }

    @Then("it describes the relationship {string} from {string} to many {string} with the inverse {string}")
    public void theModelDescribesTheRelationship(final String relation, final String source, final String target,
            final String inverse) {
        final Relationship found = model().requireConcept(source).relation(relation).orElseThrow();
        assertThat(found.target()).isEqualTo(target);
        assertThat(found.cardinality()).isEqualTo(Cardinality.MANY);
        assertThat(found.inverse()).isEqualTo(inverse);
    }

    @Then("the build fails with {string} naming {string} and asking for {string}")
    public void theBuildFails(final String code, final String subject, final String fix) {
        assertThat(this.result.succeeded()).isFalse();
        assertThat(this.result.model()).isEmpty();
        assertThat(this.result.errors()).singleElement().asString().startsWith(code + ": ").contains(subject, fix,
                "Mitigation:");
    }

    @Then("the build fails with {string} naming {string} and {string}")
    public void theBuildFailsNaming(final String code, final String subject, final String value) {
        assertThat(this.result.succeeded()).isFalse();
        assertThat(this.result.errors()).singleElement().asString().startsWith(code + ": ").contains(subject,
                "'" + value + "'", "Mitigation:");
    }

    @Then("it declares the datatype property {string} with a range of one of {string} and {string}")
    public void theOntologyDeclaresAnEnumeration(final String property, final String first, final String second) {
        assertThat(subject("shop:" + property + " a owl:DatatypeProperty")).contains("owl:oneOf ( \"" + first
                + "\"^^xsd:string \"" + second + "\"^^xsd:string )");
    }

    @Then("the ontology declares the class {string} and the class {string}")
    public void theOntologyDeclaresTheClasses(final String first, final String second) {
        assertThat(ontology()).contains("\nshop:" + first + " a owl:Class", "\nshop:" + second + " a owl:Class");
    }

    @Then("it declares the datatype property {string} with the range {string}")
    public void theOntologyDeclaresTheDatatypeProperty(final String property, final String range) {
        assertThat(subject("shop:" + property + " a owl:DatatypeProperty")).contains("rdfs:range " + range);
    }

    @Then("it declares the object property {string} from {string} to {string} with the inverse {string}")
    public void theOntologyDeclaresTheObjectProperty(final String property, final String domain, final String range,
            final String inverse) {
        assertThat(subject("shop:" + property + " a owl:ObjectProperty")).contains("rdfs:domain shop:" + domain,
                "rdfs:range shop:" + range);
        assertThat(subject("shop:" + inverse + " a owl:ObjectProperty")).contains("owl:inverseOf shop:" + property);
    }

    @Then("the ontology declares {string} as a subclass of {string} with the definition {string}")
    public void theOntologyDeclaresTheSubclass(final String narrower, final String broader, final String definition) {
        assertThat(subject("shop:" + narrower + " a owl:Class")).contains("rdfs:subClassOf shop:" + broader,
                "skos:definition \"" + definition + "\"", "sg:kind sg:Concept");
    }

    @Then("the ontology declares {string} as a transitive object property")
    public void theOntologyDeclaresTheTransitiveProperty(final String property) {
        assertThat(subject("shop:" + property + " a owl:ObjectProperty")).contains("owl:TransitiveProperty");
    }

    private SemanticModel model() {
        assertThat(this.result.errors()).isEmpty();
        return SemanticModelJson.read(this.result.model().orElseThrow());
    }

    private String ontology() {
        assertThat(this.result.errors()).isEmpty();
        return this.result.ontology().orElseThrow();
    }

    /** The Turtle statements of one subject, from its head to its closing dot. */
    private String subject(final String head) {
        final String ontology = ontology();
        final int start = ontology.indexOf("\n" + head);
        assertThat(start).as("the ontology has a subject %s", head).isNotNegative();
        return ontology.substring(start, ontology.indexOf(" .\n", start));
    }
}
