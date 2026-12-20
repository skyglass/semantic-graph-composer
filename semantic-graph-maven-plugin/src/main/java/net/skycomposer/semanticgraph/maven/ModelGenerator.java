package net.skycomposer.semanticgraph.maven;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

import net.skycomposer.semanticgraph.maven.DomainModel.ConceptRow;
import net.skycomposer.semanticgraph.maven.DomainModel.EventRow;
import net.skycomposer.semanticgraph.maven.DomainModel.Field;
import net.skycomposer.semanticgraph.maven.DomainModel.Kind;
import net.skycomposer.semanticgraph.maven.DomainModel.Multiplicity;
import net.skycomposer.semanticgraph.maven.DomainModel.RelationshipCell;
import net.skycomposer.semanticgraph.maven.DomainModel.RuleRow;

/**
 * Writes the annotated model of a client application from its domain models (ADR-20): an abstract, annotated
 * {@code <Concept>Base} per concept, a record per domain event, and the package's {@code @Ontology}. The developer's
 * {@code <Concept> extends <Concept>Base} is never written.
 */
public final class ModelGenerator {
    private static final String ANNOTATIONS = "net.skycomposer.semanticgraph.annotation.";
    private static final Map<String, String> JAVA_TYPES = Map.of("TEXT", "String", "INTEGER", "int", "BIGINT", "long",
            "DECIMAL", "java.math.BigDecimal", "DOUBLE", "double", "BOOLEAN", "boolean", "DATE", "java.time.LocalDate",
            "TIMESTAMP", "java.time.Instant", "UUID", "java.util.UUID", "JSON", "java.util.Map<String, Object>");

    /**
     * What the generator wrote, or why it refused.
     *
     * @param sources  the Java sources by their path below the output folder, in path order
     * @param problems every {@code E-SGR-GEN} problem; when not empty, no source is written
     */
    public record Generated(SortedMap<String, String> sources, List<String> problems) {
    }

    private final String packageName;
    private final List<String> problems = new ArrayList<>();
    private final Map<String, ConceptRow> concepts = new HashMap<>();
    private final Map<String, DomainModel> origins = new HashMap<>();

    private ModelGenerator(final String packageName) {
        this.packageName = packageName;
    }

    /**
     * @param base        the project's folder, against which the headers and errors name the files
     * @param models      the {@code model.md} files
     * @param packageName the Java package of the generated classes
     * @return the generated sources, or the problems that refused them
     */
    public static Generated generate(final Path base, final List<Path> models, final String packageName) {
        final ModelGenerator generator = new ModelGenerator(packageName);
        final Path absoluteBase = base.toAbsolutePath().normalize();
        final List<DomainModel> read = models.stream().map(model -> {
            final Path absolute = absoluteBase.resolve(model).normalize();
            return DomainModelReader.read(absolute, absoluteBase.relativize(absolute), generator.problems);
        }).toList();
        return generator.generate(read);
    }

    private Generated generate(final List<DomainModel> models) {
        for (final DomainModel model : models) {
            for (final ConceptRow concept : model.concepts()) {
                if (this.concepts.putIfAbsent(concept.name(), concept) != null) {
                    this.problems.add(DomainModelReader.problem("E-SGR-GEN-6", model.file(), concept.line(),
                            "the concept " + concept.name() + " is listed twice.", "Keep one row of "
                                    + concept.name() + " in the domain models."));
                } else {
                    this.origins.put(concept.name(), model);
                }
            }
        }
        for (final DomainModel model : models) {
            for (final ConceptRow concept : model.concepts()) {
                concept.relationships().forEach(relationship -> known(model, concept.line(), relationship.target(),
                        "the relationship " + concept.name() + "." + relationship.name()));
                concept.broader().forEach(broader -> known(model, concept.line(), broader, "the broader concept of "
                        + concept.name()));
            }
            model.rules().forEach(rule -> known(model, rule.line(), rule.concept(), "the rule " + rule.id()));
            model.events().forEach(event -> known(model, event.line(), event.aggregate(), "the event "
                    + event.name()));
            model.events().forEach(event -> recordingTime(model, event));
        }
        final SortedMap<String, String> sources = new TreeMap<>();
        if (!this.problems.isEmpty()) {
            return new Generated(sources, List.copyOf(this.problems));
        }
        final String folder = this.packageName.replace('.', '/') + "/";
        for (final DomainModel model : models) {
            model.namespace().ifPresent(namespace -> sources.put(folder + "package-info.java", packageInfo(model,
                    namespace)));
            for (final ConceptRow concept : model.concepts()) {
                sources.put(folder + concept.name() + "Base.java", base(model, concept));
            }
            for (final EventRow event : model.events()) {
                sources.put(folder + event.name() + ".java", event(model, event));
            }
        }
        return new Generated(sources, List.of());
    }

    private void known(final DomainModel model, final int line, final String concept, final String what) {
        if (!this.concepts.containsKey(concept)) {
            this.problems.add(DomainModelReader.problem("E-SGR-GEN-5", model.file(), line, what + " names the concept "
                    + concept + ", which no domain model lists.", "Add a row of " + concept
                            + " to the concept table, or name a concept it has."));
        }
    }

    private String packageInfo(final DomainModel model, final String namespace) {
        final StringBuilder source = new StringBuilder(header(model));
        source.append("/** The ontology ").append(namespace).append(" of the concepts in this package. */\n");
        source.append("@Ontology(namespace = ").append(literal(namespace));
        if (!model.prefix().isEmpty()) {
            source.append(", prefix = ").append(literal(model.prefix()));
        }
        source.append(")\npackage ").append(this.packageName).append(";\n\nimport ").append(ANNOTATIONS)
                .append("Ontology;\n");
        return source.toString();
    }

    private String base(final DomainModel model, final ConceptRow concept) {
        final TreeSet<String> imports = new TreeSet<>();
        final StringBuilder body = new StringBuilder();
        if (!concept.definition().isEmpty()) {
            body.append("/** ").append(concept.definition().replace("*/", "* /")).append(" */\n");
        }
        switch (concept.kind()) {
        case AGGREGATE -> body.append(annotation(imports, "Aggregate")).append('(').append(concept.appendOnly()
                ? "value = " + literal(concept.name()) + ", appendOnly = true" : literal(concept.name())).append(")\n");
        case ENTITY -> body.append(annotation(imports, "DomainEntity")).append('(').append(literal(concept.name()))
                .append(")\n");
        case VALUE_OBJECT -> body.append(annotation(imports, "ValueObject")).append('(')
                .append(literal(concept.name())).append(")\n");
        case CONCEPT -> { }
        }
        if (concept.asynchronousWrites()) {
            body.append(annotation(imports, "AsynchronousWrites")).append('\n');
        }
        final List<String> conceptArguments = new ArrayList<>();
        if (concept.kind() == Kind.CONCEPT) {
            conceptArguments.add("value = " + literal(concept.name()));
        }
        if (!concept.definition().isEmpty()) {
            conceptArguments.add("definition = " + literal(concept.definition()));
        }
        if (!concept.broader().isEmpty()) {
            final List<String> classes = concept.broader().stream().map(broader -> broader + "Base.class").toList();
            conceptArguments.add("broader = " + (classes.size() == 1 ? classes.getFirst()
                    : "{ " + String.join(", ", classes) + " }"));
        }
        if (!conceptArguments.isEmpty() || concept.kind() == Kind.CONCEPT) {
            body.append(annotation(imports, "Concept")).append('(').append(String.join(", ", conceptArguments))
                    .append(")\n");
        }
        for (final RuleRow rule : model.rules()) {
            if (rule.concept().equals(concept.name())) {
                body.append(annotation(imports, "Rule")).append("(id = ").append(literal(rule.id()))
                        .append(", statement = ").append(literal(rule.statement())).append(")\n");
            }
        }
        body.append("public abstract class ").append(concept.name()).append("Base {\n");
        final List<String> members = new ArrayList<>();
        concept.identity().ifPresent(identity -> members.add("    " + annotation(imports, "Identity") + "\n    protected "
                + type(imports, identity.datatype()) + " " + identity.name() + ";\n"));
        for (final Field attribute : concept.attributes()) {
            if (attribute.aggregateVersion()) {
                members.add("    " + annotation(imports, "AggregateVersion") + "\n    protected long " + attribute.name()
                        + ";\n");
                continue;
            }
            final List<String> arguments = new ArrayList<>();
            if (attribute.datatype().equals("JSON")) {
                arguments.add("type = " + annotation(imports, "Datatype").substring(1) + ".JSON");
            }
            if (attribute.required()) {
                arguments.add("required = true");
            }
            if (!attribute.replacedBy().isEmpty()) {
                arguments.add("replacedBy = " + literal(attribute.replacedBy()));
            }
            // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
            if (!attribute.values().isEmpty()) {
                arguments.add("values = " + literals(attribute.values()));
            }
            if (!attribute.deprecatedValues().isEmpty()) {
                arguments.add("deprecatedValues = " + literals(attribute.deprecatedValues()));
            }
            members.add("    " + deprecation(attribute.deprecatedSince()) + annotation(imports, "Attribute") + (arguments.isEmpty() ? ""
                    : "(" + String.join(", ", arguments) + ")") + "\n    protected " + type(imports,
                            attribute.datatype()) + " " + attribute.name() + ";\n");
        }
        for (final RelationshipCell relationship : concept.relationships()) {
            final List<String> arguments = new ArrayList<>();
            if (relationship.multiplicity() == Multiplicity.ONE) {
                arguments.add("cardinality = " + annotation(imports, "Cardinality").substring(1) + ".ONE");
            }
            if (!relationship.inverse().isEmpty()) {
                arguments.add("inverse = " + literal(relationship.inverse()));
            }
            if (relationship.transitive()) {
                arguments.add("transitive = true");
            }
            if (relationship.symmetric()) {
                arguments.add("symmetric = true");
            }
            if (!relationship.replacedBy().isEmpty()) {
                arguments.add("replacedBy = " + literal(relationship.replacedBy()));
            }
            String target = relationship.target() + "Base";
            if (relationship.multiplicity() == Multiplicity.MANY) {
                imports.add("java.util.Set");
                target = "Set<" + target + ">";
            }
            members.add("    " + deprecation(relationship.deprecatedSince()) + annotation(imports, "Relation") + (arguments.isEmpty() ? ""
                    : "(" + String.join(", ", arguments) + ")") + "\n    protected " + target + " "
                    + relationship.name() + ";\n");
        }
        if (concept.kind() == Kind.AGGREGATE && model.events().stream().anyMatch(event -> event.aggregate().equals(
                concept.name()))) {
            imports.add("java.util.ArrayList");
            imports.add("java.util.List");
            members.add("    " + annotation(imports, "RegisteredEvents") + "\n    protected final List<Object> "
                    + "registeredEvents = new ArrayList<>();\n");
            members.add("    /**\n     * Registers a domain event of this aggregate's next change: its save or delete records "
                    + "it in the same\n     * transaction.\n     *\n     * @param event the event\n     */\n"
                    + "    protected void registerEvent(final Object event) {\n        this.registeredEvents.add(event);\n"
                    + "    }\n");
        }
        body.append(String.join("\n", members)).append("}\n");
        return header(model) + "package " + this.packageName + ";\n\n" + imports(imports) + body;
    }

    /** A member deprecated in the domain model is deprecated for removal in Java, so javac warns its users. */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    private static String deprecation(final String since) {
        return since.isEmpty() ? "" : "@Deprecated(since = " + literal(since) + ", forRemoval = true)\n    ";
    }

    /** An event needs exactly one recording time, a TIMESTAMP, which the repository records it with. */
    // [impl -> dsn~events-recorded-with-their-change~1]
    private void recordingTime(final DomainModel model, final EventRow event) {
        final List<Field> times = event.fields().stream().filter(Field::recordingTime).toList();
        if (times.size() != 1 || !times.getFirst().datatype().equals("TIMESTAMP")) {
            this.problems.add(DomainModelReader.problem("E-SGR-GEN-8", model.file(), event.line(), "the event "
                    + event.name() + " has " + (times.size() == 1 ? "a recording time that is no TIMESTAMP"
                            : times.size() + " fields marked ', recording time'") + ".", "Mark exactly one TIMESTAMP "
                                    + "field of the event with ', recording time', the time the client recorded it."));
        }
    }

    private String event(final DomainModel model, final EventRow event) {
        final TreeSet<String> imports = new TreeSet<>();
        final StringBuilder body = new StringBuilder();
        body.append(annotation(imports, "DomainEvent")).append("(aggregate = ").append(event.aggregate())
                .append("Base.class").append(event.version() == 1 ? "" : ", version = " + event.version())
                .append(")\npublic record ").append(event.name()).append('(');
        body.append(String.join(", ", event.fields().stream().map(field -> (field.recordingTime() ? annotation(
                imports, "RecordedAt") + " " : "") + type(imports, field.datatype()) + " " + field.name()).toList()));
        body.append(") {\n}\n");
        return header(model) + "package " + this.packageName + ";\n\n" + imports(imports) + body;
    }

    private static String annotation(final TreeSet<String> imports, final String name) {
        imports.add(ANNOTATIONS + name);
        return "@" + name;
    }

    private static String type(final TreeSet<String> imports, final String datatype) {
        final String type = JAVA_TYPES.get(datatype);
        if (type.startsWith("java.util.Map")) {
            imports.add("java.util.Map");
            return "Map<String, Object>";
        }
        if (type.contains(".")) {
            imports.add(type);
            return type.substring(type.lastIndexOf('.') + 1);
        }
        return type;
    }

    /** @return the imports, the {@code java} ones first, each group sorted and followed by an empty line */
    private static String imports(final TreeSet<String> imports) {
        final StringBuilder java = new StringBuilder();
        final StringBuilder other = new StringBuilder();
        for (final String type : imports) {
            (type.startsWith("java.") ? java : other).append("import ").append(type).append(";\n");
        }
        return (java.isEmpty() ? "" : java + "\n") + (other.isEmpty() ? "" : other + "\n");
    }

    private static String header(final DomainModel model) {
        return "// Generated by semantic-graph-maven-plugin from " + model.file().toString().replace('\\', '/')
                + ". Do not edit: change the specification and build again.\n";
    }

    private static String literals(final List<String> values) {
        return "{ " + String.join(", ", values.stream().map(ModelGenerator::literal).toList()) + " }";
    }

    private static String literal(final String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
