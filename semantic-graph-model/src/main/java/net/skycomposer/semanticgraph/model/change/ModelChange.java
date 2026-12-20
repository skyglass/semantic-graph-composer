package net.skycomposer.semanticgraph.model.change;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddAttribute;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddConcept;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.AddRelationship;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.ChangeValues;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.CopyValues;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.Deprecate;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.MakeOptional;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.RemoveAttribute;
import net.skycomposer.semanticgraph.model.change.ModelChangeStep.RemoveRelationship;

/**
 * The change from a released semantic model to the compiled one (ADR-23): the steps a migration applies, in order, its
 * kind, and the changes it refuses because the clients of the released version or the stored data would not survive
 * them.
 *
 * @param previous the released model
 * @param next     the compiled model
 * @param kind     the kind of the change
 * @param steps    the steps, additions first, then relaxations, deprecations, copies, and removals
 * @param refused  the refused changes, each an error message with its mitigation; empty when the change is safe
 */
public record ModelChange(SemanticModel previous, SemanticModel next, ChangeKind kind, List<ModelChangeStep> steps,
        List<String> refused) {
    /** Checks the change. */
    public ModelChange {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(next, "next");
        Objects.requireNonNull(kind, "kind");
        steps = List.copyOf(steps);
        refused = List.copyOf(refused);
    }

    /**
     * @param previous the released model, {@link SemanticModel#empty()} before the first release
     * @param next     the compiled model
     * @return the change from one to the other
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    public static ModelChange between(final SemanticModel previous, final SemanticModel next) {
        final Comparison comparison = new Comparison();
        for (final Concept concept : next.concepts()) {
            previous.concept(concept.name()).ifPresentOrElse(before -> comparison.concept(before, concept),
                    () -> comparison.additions.add(new AddConcept(concept)));
        }
        for (final Concept before : previous.concepts()) {
            if (next.concept(before.name()).isEmpty()) {
                comparison.refused.add(ErrorMessage.of("E-SGR-MIG-2", "The compiled semantic model removes the concept "
                        + before.name() + ", which the released model has.",
                        "Keep the concept; the deprecation of a concept follows in a later version of the library."));
            }
        }
        final List<ModelChangeStep> steps = new ArrayList<>(comparison.additions);
        steps.addAll(comparison.relaxations);
        steps.addAll(comparison.deprecations);
        steps.addAll(comparison.copies);
        steps.addAll(comparison.removals);
        final ChangeKind kind = previous.equals(next) ? ChangeKind.UNCHANGED
                : comparison.removals.isEmpty() ? ChangeKind.COMPATIBLE : ChangeKind.BREAKING;
        return new ModelChange(previous, next, kind, steps, comparison.refused);
    }

    /** @return whether the change has no refused part */
    public boolean safe() {
        return this.refused.isEmpty();
    }

    /** The steps and refusals collected while comparing, by group. */
    private static String kindOf(final Concept concept) {
        return concept.appendOnly() ? concept.kind() + " (append only)" : concept.kind().toString();
    }

    private static final class Comparison {
        private final List<ModelChangeStep> additions = new ArrayList<>();
        private final List<ModelChangeStep> relaxations = new ArrayList<>();
        private final List<ModelChangeStep> deprecations = new ArrayList<>();
        private final List<ModelChangeStep> copies = new ArrayList<>();
        private final List<ModelChangeStep> removals = new ArrayList<>();
        private final List<String> refused = new ArrayList<>();

        private void concept(final Concept before, final Concept after) {
            if (before.stored() != after.stored() || before.appendOnly() != after.appendOnly()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-3", "The compiled semantic model makes " + after.name()
                        + " a " + kindOf(after) + ", which the released model has as a " + kindOf(before) + ".",
                        "Keep its kind; add a new concept and deprecate the members of the old one instead."));
                return;
            }
            if (!Objects.equals(before.identity(), after.identity())) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-3", "The compiled semantic model changes the identity of "
                        + after.name() + " from " + describe(before.identity()) + " to " + describe(after.identity())
                        + ".", "Keep the identity of a released concept."));
            }
            for (final Attribute attribute : after.attributes()) {
                final Optional<Attribute> old = before.attributes().stream()
                        .filter(candidate -> candidate.name().equals(attribute.name())).findFirst();
                if (old.isEmpty()) {
                    added(after, attribute);
                } else {
                    changed(after, old.get(), attribute);
                }
            }
            for (final Relationship relation : after.relations()) {
                final Optional<Relationship> old = before.relation(relation.name());
                if (old.isEmpty()) {
                    added(after, relation);
                } else {
                    changed(after, old.get(), relation);
                }
            }
            for (final Attribute attribute : before.attributes()) {
                if (after.attributes().stream().noneMatch(candidate -> candidate.name().equals(attribute.name()))) {
                    removed(before, attribute.name(), attribute.deprecated(),
                            new RemoveAttribute(before, attribute));
                }
            }
            for (final Relationship relation : before.relations()) {
                if (after.relation(relation.name()).isEmpty()) {
                    removed(before, relation.name(), relation.deprecated(), new RemoveRelationship(before, relation));
                }
            }
        }

        private void added(final Concept concept, final Attribute attribute) {
            // The version of an aggregate has the default 0 (ADR-35), so the rows stored before get it.
            if (attribute.required() && concept.stored() && !attribute.name().equals(concept.version())) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-4", "The compiled semantic model adds the required "
                        + "attribute " + member(concept, attribute.name()) + ", which the rows stored before do not "
                        + "have.", "Add it as optional, fill it, and make it required in a later version."));
                return;
            }
            this.additions.add(new AddAttribute(concept, attribute));
            deprecated(concept, null, attribute.name(), attribute.deprecatedSince(), attribute.replacedBy());
        }

        private void added(final Concept concept, final Relationship relation) {
            if (relation.cardinality() == Cardinality.ONE && concept.stored()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-4", "The compiled semantic model adds the relationship "
                        + member(concept, relation.name()) + " to exactly one " + relation.target()
                        + ", which the rows stored before do not have.",
                        "Add it as OPTIONAL, fill it, and make it ONE in a later version."));
                return;
            }
            this.additions.add(new AddRelationship(concept, relation));
            deprecated(concept, null, relation.name(), relation.deprecatedSince(), relation.replacedBy());
        }

        private void changed(final Concept concept, final Attribute before, final Attribute after) {
            if (before.type() != after.type()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-3", "The compiled semantic model changes the datatype of "
                        + member(concept, after.name()) + " from " + before.type() + " to " + after.type() + ".",
                        "Add an attribute of the new datatype, and deprecate this one with "
                                + "@Attribute(replacedBy = ...) so the migration copies its values."));
                return;
            }
            if (!before.required() && after.required() && concept.stored()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-4", "The compiled semantic model makes the attribute "
                        + member(concept, after.name()) + " required, which rows stored before may not have.",
                        "Keep it optional in this version, fill it, and make it required in a later version."));
            } else if (before.required() && !after.required()) {
                this.relaxations.add(new MakeOptional(concept, after));
            }
            values(concept, before, after);
            deprecated(concept, before.deprecatedSince(), after.name(), after.deprecatedSince(), after.replacedBy());
        }

        // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
        private void values(final Concept concept, final Attribute before, final Attribute after) {
            if (new LinkedHashSet<>(before.values()).equals(new LinkedHashSet<>(after.values()))) {
                return;
            }
            if (!before.enumerated()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-9", "The compiled semantic model limits "
                        + member(concept, after.name()) + " to the values " + String.join(", ", after.values())
                        + ", which rows stored before may not have.", "Add a new attribute with these values, "
                                + "deprecate " + after.name() + " with replacedBy, and copy only allowed values."));
                return;
            }
            final List<String> removed = before.values().stream().filter(value -> after.enumerated()
                    && !after.values().contains(value)).toList();
            final List<String> notDeprecated = removed.stream()
                    .filter(value -> !before.deprecatedValues().contains(value)).toList();
            if (!notDeprecated.isEmpty()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-9", "The compiled semantic model removes the values "
                        + String.join(", ", notDeprecated) + " of " + member(concept, after.name())
                        + ", which the released model has not deprecated.", "Keep them in this version and "
                                + "deprecate " + String.join(", ", notDeprecated) + " first with "
                                + "@Attribute(deprecatedValues = ...); remove them in a later version."));
                return;
            }
            if (!concept.stored()) {
                return;
            }
            (removed.isEmpty() ? this.relaxations : this.removals).add(new ChangeValues(concept, after));
        }

        private void changed(final Concept concept, final Relationship before, final Relationship after) {
            if (!before.target().equals(after.target()) || before.cardinality() != after.cardinality()) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-3", "The compiled semantic model changes the relationship "
                        + member(concept, after.name()) + " from " + before.cardinality() + " " + before.target()
                        + " to " + after.cardinality() + " " + after.target() + ".",
                        "Add a relationship with the new target or cardinality, and deprecate this one with "
                                + "@Relation(replacedBy = ...)."));
                return;
            }
            deprecated(concept, before.deprecatedSince(), after.name(), after.deprecatedSince(), after.replacedBy());
        }

        private void deprecated(final Concept concept, final String before, final String name, final String since,
                final String replacedBy) {
            if (since.isEmpty()) {
                return;
            }
            final boolean successorExists = concept.attribute(replacedBy).isPresent()
                    || concept.relation(replacedBy).isPresent();
            if (!replacedBy.isEmpty() && !successorExists) {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-5", "The deprecated member " + member(concept, name)
                        + " is replaced by " + replacedBy + ", which " + concept.name() + " does not have.",
                        "Name an attribute or relationship of " + concept.name() + " in replacedBy, or leave it "
                                + "empty."));
                return;
            }
            if (before != null && before.isEmpty()) {
                this.deprecations.add(new Deprecate(concept, name, since));
                final Optional<Attribute> from = concept.attribute(name);
                final Optional<Attribute> successor = concept.attribute(replacedBy);
                if (from.isPresent() && successor.isPresent() && concept.appendOnly()) {
                    // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
                    this.refused.add(ErrorMessage.of("E-SGR-MIG-8", "The compiled semantic model replaces "
                            + member(concept, name) + " by " + replacedBy + " with copied values, but " + concept.name()
                            + " is append-only, so its stored rows never change.", "Keep the stored rows as they are: "
                                    + "deprecate " + name + " without replacedBy, and let " + replacedBy + " stay empty "
                                    + "in the rows written before it."));
                } else if (from.isPresent() && successor.isPresent() && concept.stored()) {
                    this.copies.add(new CopyValues(concept, from.get(), successor.get()));
                }
            }
        }

        private void removed(final Concept concept, final String name, final boolean deprecated,
                final ModelChangeStep removal) {
            if (deprecated) {
                this.removals.add(removal);
            } else {
                this.refused.add(ErrorMessage.of("E-SGR-MIG-1", "The compiled semantic model removes or renames "
                        + member(concept, name) + ", which the released model has not deprecated.",
                        "Keep " + member(concept, name) + " in this version and deprecate it with "
                                + "@Deprecated(since = ..., forRemoval = true), naming its successor with replacedBy "
                                + "when it is renamed; remove it in a later version."));
            }
        }

        private static String member(final Concept concept, final String name) {
            return concept.name() + "." + name;
        }

        private static String describe(final Attribute identity) {
            return identity == null ? "none" : identity.name() + " " + identity.type();
        }
    }
}
