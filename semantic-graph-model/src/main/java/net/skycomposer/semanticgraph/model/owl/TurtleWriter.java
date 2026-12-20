package net.skycomposer.semanticgraph.model.owl;

import java.util.ArrayList;
import java.util.List;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.BusinessRule;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * Writes the ontology of a semantic model as OWL 2 in Turtle, so that domain experts and ontology tools (Protégé, a
 * triple store, a SHACL validator) read the same blueprint the application is built from (ADR-4):
 * <ul>
 * <li>a concept is an {@code owl:Class} with its label, its definition ({@code skos:definition}), and its broader
 * concepts ({@code rdfs:subClassOf});</li>
 * <li>an attribute is an {@code owl:DatatypeProperty} named {@code <Concept>.<attribute>}, with its XML Schema range;</li>
 * <li>a relationship is an {@code owl:ObjectProperty} named {@code <Concept>.<relationship>}; at most one target makes
 * it functional, and its inverse, transitivity, and symmetry are OWL characteristics;</li>
 * <li>the kind in domain-driven design, the business rules, and the domain events use the vocabulary {@code sg:}.</li>
 * </ul>
 */
public final class TurtleWriter {
    /** The namespace of the semantic graph composer's own vocabulary. */
    public static final String VOCABULARY = "urn:semantic-graph-composer:vocabulary#";

    private TurtleWriter() {
    }

    /**
     * @param model a valid semantic model
     * @return its ontology in Turtle
     */
    // [impl -> dsn~ontology-published-as-owl-turtle~1]
    public static String write(final SemanticModel model) {
        final String p = model.prefix() + ":";
        final StringBuilder out = new StringBuilder();
        out.append("@prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .\n")
                .append("@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .\n")
                .append("@prefix owl: <http://www.w3.org/2002/07/owl#> .\n")
                .append("@prefix xsd: <http://www.w3.org/2001/XMLSchema#> .\n")
                .append("@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n")
                .append("@prefix sg: <").append(VOCABULARY).append("> .\n")
                .append("@prefix ").append(p).append(" <").append(model.namespace()).append("> .\n\n")
                .append("<").append(ontologyIri(model.namespace())).append("> a owl:Ontology .\n");
        for (final Concept concept : model.concepts()) {
            writeConcept(out, p, concept);
            for (final Attribute attribute : concept.identityAndAttributes()) {
                writeAttribute(out, p, concept, attribute);
            }
            for (final Relationship relation : concept.relations()) {
                writeRelation(out, p, concept, relation);
            }
        }
        for (final EventType event : model.events()) {
            final List<String> lines = new ArrayList<>();
            lines.add("rdfs:subClassOf sg:DomainEvent");
            lines.add("sg:aggregate " + p + event.aggregate());
            lines.add("sg:version " + event.version());
            subject(out, p + event.name() + " a owl:Class", lines);
        }
        return out.toString();
    }

    private static void writeConcept(final StringBuilder out, final String p, final Concept concept) {
        final List<String> lines = new ArrayList<>();
        lines.add("rdfs:label " + literal(concept.label()));
        if (!concept.definition().isEmpty()) {
            lines.add("skos:definition " + literal(concept.definition()));
        }
        for (final String broader : concept.broader()) {
            lines.add("rdfs:subClassOf " + p + broader);
        }
        lines.add("sg:kind sg:" + kind(concept.kind()));
        for (final BusinessRule rule : concept.rules()) {
            lines.add("sg:rule " + literal(rule.id() + ": " + rule.statement()));
        }
        subject(out, p + concept.name() + " a owl:Class", lines);
    }

    private static void writeAttribute(final StringBuilder out, final String p, final Concept concept,
            final Attribute attribute) {
        final boolean identity = attribute.equals(concept.identity());
        final List<String> lines = new ArrayList<>();
        lines.add("rdfs:label " + literal(attribute.name()));
        lines.add("rdfs:domain " + p + concept.name());
        lines.add("rdfs:range " + (attribute.enumerated() ? oneOf(attribute) : range(attribute.type())));
        attribute.deprecatedValues().forEach(value -> lines.add("sg:deprecatedValue " + literal(value)));
        if (identity) {
            lines.add("sg:identity true");
        } else if (attribute.required()) {
            lines.add("sg:required true");
        }
        deprecation(lines, p, concept, attribute.deprecatedSince(), attribute.replacedBy());
        subject(out, p + concept.name() + "." + attribute.name() + " a owl:DatatypeProperty"
                + (identity ? ", owl:FunctionalProperty" : ""), lines);
    }

    private static void writeRelation(final StringBuilder out, final String p, final Concept concept,
            final Relationship relation) {
        final List<String> types = new ArrayList<>(List.of("owl:ObjectProperty"));
        if (relation.cardinality() != Cardinality.MANY) {
            types.add("owl:FunctionalProperty");
        }
        if (relation.transitive()) {
            types.add("owl:TransitiveProperty");
        }
        if (relation.symmetric()) {
            types.add("owl:SymmetricProperty");
        }
        final String iri = p + concept.name() + "." + relation.name();
        final List<String> lines = new ArrayList<>();
        lines.add("rdfs:label " + literal(relation.name()));
        lines.add("rdfs:domain " + p + concept.name());
        lines.add("rdfs:range " + p + relation.target());
        lines.add("sg:cardinality sg:" + relation.cardinality().name());
        deprecation(lines, p, concept, relation.deprecatedSince(), relation.replacedBy());
        subject(out, iri + " a " + String.join(", ", types), lines);
        if (relation.hasInverse()) {
            subject(out, p + relation.target() + "." + relation.inverse() + " a owl:ObjectProperty",
                    List.of("rdfs:label " + literal(relation.inverse()), "owl:inverseOf " + iri,
                            "rdfs:domain " + p + relation.target(), "rdfs:range " + p + concept.name()));
        }
    }

    /** A member deprecated for removal is {@code owl:deprecated}, with the version and its successor (ADR-23). */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    private static void deprecation(final List<String> lines, final String p, final Concept concept,
            final String since, final String replacedBy) {
        if (since.isEmpty()) {
            return;
        }
        lines.add("owl:deprecated true");
        lines.add("sg:deprecatedSince " + literal(since));
        if (!replacedBy.isEmpty()) {
            lines.add("sg:replacedBy " + p + concept.name() + "." + replacedBy);
        }
    }

    private static void subject(final StringBuilder out, final String head, final List<String> lines) {
        out.append('\n').append(head);
        for (final String line : lines) {
            out.append(" ;\n    ").append(line);
        }
        out.append(" .\n");
    }

    private static String kind(final ConceptKind kind) {
        return switch (kind) {
        case AGGREGATE -> "Aggregate";
        case ENTITY -> "Entity";
        case VALUE_OBJECT -> "ValueObject";
        case CONCEPT -> "Concept";
        };
    }

    /**
     * @param type a datatype
     * @return its XML Schema datatype, the range of a datatype property
     */
    public static String range(final Datatype type) {
        return switch (type) {
        case TEXT, UUID -> "xsd:string";
        case INTEGER -> "xsd:int";
        case BIGINT -> "xsd:long";
        case DECIMAL -> "xsd:decimal";
        case DOUBLE -> "xsd:double";
        case BOOLEAN -> "xsd:boolean";
        case DATE -> "xsd:date";
        case TIMESTAMP -> "xsd:dateTime";
        case JSON -> "rdf:JSON";
        case INFERRED -> throw new IllegalArgumentException("An attribute of a semantic model has a datatype.");
        };
    }

    // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
    private static String oneOf(final Attribute attribute) {
        final String type = range(attribute.type());
        return "[ a rdfs:Datatype ; owl:oneOf ( " + String.join(" ", attribute.values().stream()
                .map(value -> literal(value) + "^^" + type).toList()) + " ) ]";
    }

    private static String ontologyIri(final String namespace) {
        return namespace.endsWith("#") || namespace.endsWith("/") ? namespace.substring(0, namespace.length() - 1)
                : namespace;
    }

    private static String literal(final String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + '"';
    }
}
