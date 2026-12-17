package net.skycomposer.semanticgraph.model.query;

import java.util.ArrayList;
import java.util.List;

import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * A semantic query resolved against the semantic model: the concept of every step, the relationship it follows, its
 * filters, and the selected attributes. Both translators read the same path, so they answer the same question (ADR-8).
 *
 * @param steps    the resolved steps
 * @param selected the selected attributes of the last step's concept
 */
public record QueryPath(List<ResolvedStep> steps, List<Attribute> selected) {
    /**
     * @param concept the concept the step reaches
     * @param via     the relationship it follows; {@code null} for the first step
     * @param filters its filters, each with its attribute
     */
    public record ResolvedStep(Concept concept, Relationship via, List<ResolvedFilter> filters) {
    }

    /**
     * @param attribute the filtered attribute
     * @param value     the value it must equal
     */
    public record ResolvedFilter(Attribute attribute, Object value) {
    }

    /**
     * @param model the semantic model
     * @param query a semantic query
     * @return the query resolved against the model
     * @throws SemanticGraphException when the query names a concept, relationship, or attribute the model lacks
     */
    public static QueryPath resolve(final SemanticModel model, final SemanticQuery query) {
        final List<ResolvedStep> steps = new ArrayList<>();
        Concept current = null;
        for (final SemanticQuery.Step step : query.steps()) {
            Relationship via = null;
            if (current == null) {
                final String start = step.concept();
                current = model.concept(start).filter(Concept::stored).orElseThrow(() -> refusal("E-SGR-TRN-1",
                        "The query starts at '" + start + "', which is no aggregate or entity of the semantic model.",
                        "Start at one of: " + storedConcepts(model) + "."));
            } else {
                final Concept source = current;
                via = source.relation(step.relation()).orElseThrow(() -> refusal("E-SGR-TRN-3", "The concept '"
                        + source.name() + "' has no relationship '" + step.relation() + "'.",
                        "Follow one of: " + relationNames(source) + "."));
                final Concept target = model.requireConcept(via.target());
                if (!target.stored()) {
                    throw refusal("E-SGR-TRN-4", "The relationship " + source.name() + "." + via.name()
                            + " leads to the value object '" + target.name() + "', which a query cannot reach.",
                            "Select the value object's column of '" + source.name() + "' instead.");
                }
                current = target;
            }
            final List<ResolvedFilter> filters = new ArrayList<>();
            for (final SemanticQuery.Filter filter : step.filters()) {
                filters.add(new ResolvedFilter(attribute(current, filter.attribute()), filter.value()));
            }
            steps.add(new ResolvedStep(current, via, filters));
        }
        final Concept last = current;
        final List<Attribute> selected = query.selected().isEmpty() ? last.identityAndAttributes()
                : query.selected().stream().map(name -> attribute(last, name)).toList();
        return new QueryPath(List.copyOf(steps), selected);
    }

    private static Attribute attribute(final Concept concept, final String name) {
        return concept.attribute(name).orElseThrow(() -> refusal("E-SGR-TRN-2", "The concept '" + concept.name()
                + "' has no attribute '" + name + "'.", "Use one of: " + concept.identityAndAttributes().stream()
                        .map(Attribute::name).toList() + "."));
    }

    private static String storedConcepts(final SemanticModel model) {
        return model.concepts().stream().filter(Concept::stored).map(Concept::name).toList().toString();
    }

    private static String relationNames(final Concept concept) {
        return concept.relations().stream().map(Relationship::name).toList().toString();
    }

    /**
     * @param code       the error code
     * @param message    what happened
     * @param mitigation what to do
     * @return the refusal of a query
     */
    public static SemanticGraphException refusal(final String code, final String message, final String mitigation) {
        return new SemanticGraphException(ErrorMessage.of(code, message, mitigation));
    }
}
