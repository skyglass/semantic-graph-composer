package net.skycomposer.semanticgraph.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The semantic model of a subject area: the formal, logical blueprint from which the ontology, the relational schema,
 * the property graph, and the statements of the application are generated.
 *
 * @param namespace the namespace IRI of its terms
 * @param prefix    the prefix of the namespace
 * @param concepts  its concepts
 * @param events    its domain events
 */
public record SemanticModel(String namespace, String prefix, List<Concept> concepts, List<EventType> events) {
    /** Where the build puts the semantic model in JSON, in the application's jar. */
    public static final String RESOURCE = "META-INF/semantic-graph/semantic-model.json";
    /** Where the build puts the ontology in Turtle, in the application's jar. */
    public static final String ONTOLOGY_RESOURCE = "META-INF/semantic-graph/semantic-model.ttl";

    /** Checks the model. */
    public SemanticModel {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(prefix, "prefix");
        concepts = List.copyOf(concepts);
        events = List.copyOf(events);
    }

    /** @return a model without concepts */
    public static SemanticModel empty() {
        return new SemanticModel("urn:semantic-graph:empty#", "empty", List.of(), List.of());
    }

    /**
     * @param name a concept's name
     * @return the concept of that name
     */
    public Optional<Concept> concept(final String name) {
        return this.concepts.stream().filter(concept -> concept.name().equals(name)).findFirst();
    }

    /**
     * @param name a concept's name
     * @return the concept of that name
     * @throws SemanticGraphException {@code E-SGR-MOD-9} when the model has none
     */
    public Concept requireConcept(final String name) {
        return concept(name).orElseThrow(() -> new SemanticGraphException(ErrorMessage.of("E-SGR-MOD-9",
                "The semantic model has no concept '" + name + "'.",
                "Use one of its concepts: " + conceptNames() + ".")));
    }

    /**
     * @param aggregate an aggregate's name
     * @return the domain events of that aggregate, in the model's order
     */
    public List<EventType> eventsOf(final String aggregate) {
        return this.events.stream().filter(event -> event.aggregate().equals(aggregate)).toList();
    }

    /** @return the names of the concepts, separated by commas */
    public String conceptNames() {
        return this.concepts.stream().map(Concept::name).collect(Collectors.joining(", "));
    }
}
