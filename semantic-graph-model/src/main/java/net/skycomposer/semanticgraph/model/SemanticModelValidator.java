package net.skycomposer.semanticgraph.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks that a semantic model can be stored and translated: unique names, an identity for every stored concept,
 * known targets, an acyclic taxonomy, and relationships declared on one side only.
 */
public final class SemanticModelValidator {
    private SemanticModelValidator() {
    }

    /**
     * @param model a semantic model
     * @return the error of every violation, empty when the model is valid
     */
    // [impl -> dsn~semantic-model-compiled-at-build-time~1]
    public static List<String> validate(final SemanticModel model) {
        final List<String> errors = new ArrayList<>();
        final Map<String, Concept> byName = new HashMap<>();
        for (final Concept concept : model.concepts()) {
            final Concept other = byName.putIfAbsent(concept.name(), concept);
            if (other != null) {
                errors.add(ErrorMessage.of("E-SGR-MOD-1", "The concept name '" + concept.name() + "' is used by "
                        + other.javaType() + " and " + concept.javaType() + ".",
                        "Give each class its own concept name with the annotation's value."));
            }
        }
        for (final Concept concept : model.concepts()) {
            checkIdentity(concept, errors);
            checkRelations(concept, byName, errors);
            checkBroader(concept, byName, errors);
        }
        checkTaxonomyIsAcyclic(model, byName, errors);
        for (final EventType event : model.events()) {
            final Concept aggregate = byName.get(event.aggregate());
            if (aggregate == null || aggregate.kind() != ConceptKind.AGGREGATE) {
                errors.add(ErrorMessage.of("E-SGR-MOD-6", "The domain event " + event.javaType()
                        + " happens to '" + event.aggregate() + "', which is no aggregate.",
                        "Name a class annotated with @Aggregate in @DomainEvent(aggregate = ...)."));
            } else if (aggregate.versionAttribute().isEmpty()) {
                // [impl -> dsn~events-recorded-with-their-change~1]
                errors.add(ErrorMessage.of("E-SGR-MOD-11", "The domain event " + event.javaType() + " happens to the "
                        + "aggregate '" + aggregate.name() + "', which has no aggregate version.", "Give the aggregate "
                                + "a version with @AggregateVersion: an event row is identified by the version its "
                                + "change writes."));
            }
        }
        return List.copyOf(errors);
    }

    private static void checkIdentity(final Concept concept, final List<String> errors) {
        if (concept.stored() && concept.identity() == null) {
            errors.add(ErrorMessage.of("E-SGR-MOD-2", "The " + kindName(concept.kind()) + " '" + concept.name() + "' ("
                    + concept.javaType() + ") has no identity.", "Annotate exactly one field with @Identity."));
        }
    }

    private static void checkRelations(final Concept concept, final Map<String, Concept> byName,
            final List<String> errors) {
        for (final Relationship relation : concept.relations()) {
            final Concept target = byName.get(relation.target());
            final String member = concept.name() + "." + relation.name();
            if (target == null) {
                errors.add(ErrorMessage.of("E-SGR-MOD-3", "The relationship " + member + " points to '"
                        + relation.target() + "', which is no concept of the semantic model.",
                        "Annotate the target class with @Aggregate, @DomainEntity, or @ValueObject."));
            } else if (target.kind() == ConceptKind.CONCEPT) {
                errors.add(ErrorMessage.of("E-SGR-MOD-7", "The relationship " + member + " points to the concept '"
                        + target.name() + "', which has no storage of its own.",
                        "Point it to an aggregate, an entity, or a value object, or make the target one of them."));
            } else if (relation.hasInverse() && target.relation(relation.inverse()).isPresent()) {
                errors.add(ErrorMessage.of("E-SGR-MOD-8", "The relationship " + member + " names the inverse '"
                        + relation.inverse() + "', which " + target.name() + " declares as a relationship of its own.",
                        "Declare the relationship on one side only, and name the other direction as its inverse."));
            }
        }
    }

    private static void checkBroader(final Concept concept, final Map<String, Concept> byName,
            final List<String> errors) {
        for (final String broader : concept.broader()) {
            if (!byName.containsKey(broader)) {
                errors.add(ErrorMessage.of("E-SGR-MOD-4", "The concept '" + concept.name() + "' is narrower than '"
                        + broader + "', which is no concept of the semantic model.",
                        "Annotate the broader class with @Concept, @Aggregate, @DomainEntity, or @ValueObject."));
            }
        }
    }

    private static void checkTaxonomyIsAcyclic(final SemanticModel model, final Map<String, Concept> byName,
            final List<String> errors) {
        for (final Concept concept : model.concepts()) {
            if (reaches(concept.name(), concept, byName, new HashSet<>())) {
                errors.add(ErrorMessage.of("E-SGR-MOD-5", "The concept '" + concept.name()
                        + "' is broader than itself through its broader concepts.",
                        "Remove one of the broader concepts so that the taxonomy has no cycle."));
            }
        }
    }

    private static boolean reaches(final String start, final Concept concept, final Map<String, Concept> byName,
            final Set<String> seen) {
        for (final String broader : concept.broader()) {
            if (broader.equals(start)) {
                return true;
            }
            final Concept next = byName.get(broader);
            if (next != null && seen.add(broader) && reaches(start, next, byName, seen)) {
                return true;
            }
        }
        return false;
    }

    private static String kindName(final ConceptKind kind) {
        return kind == ConceptKind.AGGREGATE ? "aggregate" : "entity";
    }
}
