package net.skycomposer.semanticgraph.test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * Random valid semantic models for property-based tests (jqwik, ADR-32): one to five aggregates with up to four
 * attributes of every datatype, some with asynchronous writes, and up to two relationships each to aggregates of the
 * model, with every cardinality.
 */
public final class RandomModels {
    private static final List<Datatype> DATATYPES = List.of(Datatype.TEXT, Datatype.INTEGER, Datatype.BIGINT,
            Datatype.DECIMAL, Datatype.DOUBLE, Datatype.BOOLEAN, Datatype.DATE, Datatype.TIMESTAMP, Datatype.UUID,
            Datatype.JSON);
    private static final List<Cardinality> CARDINALITIES = List.of(Cardinality.ONE, Cardinality.OPTIONAL,
            Cardinality.MANY);

    private RandomModels() {
    }

    /** @return random valid semantic models */
    public static Arbitrary<SemanticModel> models() {
        return Arbitraries.randomValue(RandomModels::model);
    }

    private static SemanticModel model(final Random random) {
        final Set<String> names = new LinkedHashSet<>();
        final int count = 1 + random.nextInt(5);
        while (names.size() < count) {
            names.add("C" + word(random));
        }
        final List<String> concepts = List.copyOf(names);
        final List<Concept> built = new ArrayList<>();
        for (final String name : concepts) {
            final Set<String> members = new LinkedHashSet<>();
            final Attribute identity = new Attribute("id" + word(random), random.nextBoolean() ? Datatype.TEXT
                    : Datatype.UUID, true);
            members.add(identity.name());
            final List<Attribute> attributes = new ArrayList<>();
            for (int i = random.nextInt(5); i > 0; i--) {
                final String attribute = "a" + word(random);
                if (members.add(attribute)) {
                    attributes.add(new Attribute(attribute, DATATYPES.get(random.nextInt(DATATYPES.size())),
                            random.nextBoolean()));
                }
            }
            final List<Relationship> relations = new ArrayList<>();
            for (int i = random.nextInt(3); i > 0; i--) {
                final String relation = "r" + word(random);
                if (members.add(relation)) {
                    relations.add(new Relationship(relation, concepts.get(random.nextInt(concepts.size())),
                            CARDINALITIES.get(random.nextInt(CARDINALITIES.size())), "", false, false));
                }
            }
            built.add(new Concept(name, "com.example.random." + name, ConceptKind.AGGREGATE, "", "", List.of(),
                    identity, attributes, relations, List.of(), random.nextBoolean()));
        }
        return new SemanticModel("urn:semantic-graph:com.example.random#", "random", built, List.of());
    }

    private static String word(final Random random) {
        final StringBuilder word = new StringBuilder();
        for (int i = 2 + random.nextInt(6); i > 0; i--) {
            word.append((char) ('a' + random.nextInt(26)));
        }
        return word.toString();
    }
}
