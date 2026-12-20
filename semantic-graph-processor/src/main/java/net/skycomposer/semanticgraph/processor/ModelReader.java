package net.skycomposer.semanticgraph.processor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Types;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.AsynchronousWrites;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Concept;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.annotation.DomainEntity;
import net.skycomposer.semanticgraph.annotation.DomainEvent;
import net.skycomposer.semanticgraph.annotation.Identity;
import net.skycomposer.semanticgraph.annotation.RecordedAt;
import net.skycomposer.semanticgraph.annotation.Relation;
import net.skycomposer.semanticgraph.annotation.Rule;
import net.skycomposer.semanticgraph.annotation.ValueObject;
import net.skycomposer.semanticgraph.model.BusinessRule;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Enumerations;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.Relationship;

/** Reads the concepts and events of the semantic model from annotated type elements. */
final class ModelReader {
    private static final String SUPPORTED_TYPES = "String, int, long, double, boolean, their boxes, BigDecimal, "
            + "LocalDate, Instant, OffsetDateTime, LocalDateTime, ZonedDateTime, UUID, and enums";

    private final ProcessingEnvironment environment;
    private final Map<String, TypeElement> concepts;
    private final SemanticModelProcessor.Diagnostics diagnostics;
    private final Types types;

    ModelReader(final ProcessingEnvironment environment, final Map<String, TypeElement> concepts,
            final SemanticModelProcessor.Diagnostics diagnostics) {
        this.environment = environment;
        this.concepts = concepts;
        this.diagnostics = diagnostics;
        this.types = environment.getTypeUtils();
    }

    net.skycomposer.semanticgraph.model.Concept concept(final TypeElement type) {
        final List<String> kinds = new ArrayList<>();
        ConceptKind kind = ConceptKind.CONCEPT;
        if (type.getAnnotation(Aggregate.class) != null) {
            kinds.add("@Aggregate");
            kind = ConceptKind.AGGREGATE;
        }
        if (type.getAnnotation(DomainEntity.class) != null) {
            kinds.add("@DomainEntity");
            kind = ConceptKind.ENTITY;
        }
        if (type.getAnnotation(ValueObject.class) != null) {
            kinds.add("@ValueObject");
            kind = ConceptKind.VALUE_OBJECT;
        }
        if (kinds.size() > 1) {
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-1", "The class " + type.getQualifiedName()
                    + " is annotated as " + String.join(" and ", kinds) + " at once.",
                    "Choose one of @Aggregate, @DomainEntity, or @ValueObject."));
            return null;
        }
        final Concept description = type.getAnnotation(Concept.class);
        final List<String> broader = new ArrayList<>();
        for (final TypeElement broaderType : classValues(type, Concept.class, "broader")) {
            final Optional<String> name = conceptName(broaderType);
            if (name.isPresent()) {
                broader.add(name.get());
            } else {
                this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-5", "The concept " + type.getQualifiedName()
                        + " is narrower than " + broaderType.getQualifiedName() + ", which is no concept.",
                        "Annotate " + broaderType.getSimpleName() + " with @Concept, @Aggregate, @DomainEntity, or "
                                + "@ValueObject."));
            }
        }
        final Members members = members(type);
        final boolean asynchronous = type.getAnnotation(AsynchronousWrites.class) != null;
        final Aggregate aggregate = type.getAnnotation(Aggregate.class);
        final boolean appendOnly = aggregate != null && aggregate.appendOnly();
        if (appendOnly && !members.version().isEmpty()) {
            // [impl -> dsn~append-only-aggregates-refused-changes-by-the-database~1]
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-14", "The aggregate " + type.getQualifiedName()
                    + " is append-only but has a version, which an aggregate that is never changed does not need.",
                    "Remove @AggregateVersion from " + type.getSimpleName() + ", or remove appendOnly = true from its "
                            + "@Aggregate if it changes."));
        }
        if (asynchronous && kind != ConceptKind.AGGREGATE) {
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-4", "The class " + type.getQualifiedName()
                    + " has asynchronous writes but is no aggregate.",
                    "Write asynchronously only aggregates: move @AsynchronousWrites to the aggregate's root."));
        } else if (asynchronous && !appendOnly && members.version().isEmpty()) {
            // [impl -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-11", "The aggregate " + type.getQualifiedName()
                    + " has asynchronous writes but no version, which its idempotency key needs.",
                    "Add a field 'protected long version;' annotated with @AggregateVersion; every save writes the "
                            + "version it loaded plus one."));
        }
        if (!members.version().isEmpty() && kind != ConceptKind.AGGREGATE) {
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-12", "The class " + type.getQualifiedName()
                    + " has a field annotated with @AggregateVersion but is no aggregate.",
                    "Annotate the version of the aggregate's root only."));
        }
        final List<BusinessRule> rules = new ArrayList<>();
        for (final Rule rule : type.getAnnotationsByType(Rule.class)) {
            rules.add(new BusinessRule(rule.id(), rule.statement()));
        }
        return new net.skycomposer.semanticgraph.model.Concept(conceptName(type).orElseThrow(),
                type.getQualifiedName().toString(), kind, description == null ? "" : description.label(),
                description == null ? "" : description.definition(), broader, members.identity(),
                members.attributes(), members.relations(), rules, asynchronous, members.version(), appendOnly);
    }

    EventType event(final TypeElement type) {
        final DomainEvent event = type.getAnnotation(DomainEvent.class);
        final List<TypeElement> aggregates = classValues(type, DomainEvent.class, "aggregate");
        final Optional<String> aggregate = aggregates.isEmpty() ? Optional.empty() : conceptName(aggregates.getFirst());
        if (aggregate.isEmpty()) {
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-8", "The domain event " + type.getQualifiedName()
                    + " happens to a class that is no concept.",
                    "Name a class annotated with @Aggregate in @DomainEvent(aggregate = ...)."));
            return null;
        }
        final List<net.skycomposer.semanticgraph.model.Attribute> fields = new ArrayList<>();
        int recordingTimes = 0;
        boolean timestamps = true;
        for (final VariableElement field : ElementFilter.fieldsIn(type.getEnclosedElements())) {
            if (!field.getModifiers().contains(Modifier.STATIC)) {
                final Optional<Datatype> datatype = datatype(field, Datatype.INFERRED);
                datatype.ifPresent(each -> fields.add(new net.skycomposer.semanticgraph.model.Attribute(
                        field.getSimpleName().toString(), each, false)));
                if (field.getAnnotation(RecordedAt.class) != null) {
                    recordingTimes++;
                    timestamps &= datatype.filter(Datatype.TIMESTAMP::equals).isPresent();
                }
            }
        }
        if (recordingTimes != 1 || !timestamps) {
            // [impl -> dsn~events-recorded-with-their-change~1]
            this.diagnostics.error(type, ErrorMessage.of("E-SGR-PROC-13", "The domain event " + type.getQualifiedName()
                    + " has " + (recordingTimes == 1 ? "a recording time that is no Instant"
                            : recordingTimes + " fields annotated with @RecordedAt") + ".", "Annotate exactly one "
                                    + "field of the event, an Instant set once per business operation, with "
                                    + "@RecordedAt: it is the event's recording time."));
            return null;
        }
        return new EventType(event.value().isEmpty() ? type.getSimpleName().toString() : event.value(),
                type.getQualifiedName().toString(), aggregate.get(), event.version(), fields);
    }

    private record Members(net.skycomposer.semanticgraph.model.Attribute identity,
            List<net.skycomposer.semanticgraph.model.Attribute> attributes, List<Relationship> relations,
            String version) {
    }

    private Members members(final TypeElement type) {
        net.skycomposer.semanticgraph.model.Attribute identity = null;
        final List<net.skycomposer.semanticgraph.model.Attribute> attributes = new ArrayList<>();
        final List<Relationship> relations = new ArrayList<>();
        String version = "";
        for (final VariableElement field : fields(type)) {
            final Identity id = field.getAnnotation(Identity.class);
            final Attribute attribute = field.getAnnotation(Attribute.class);
            final Relation relation = field.getAnnotation(Relation.class);
            if (id != null) {
                if (identity != null) {
                    this.diagnostics.error(field, ErrorMessage.of("E-SGR-PROC-6", "The class "
                            + type.getQualifiedName() + " has more than one field annotated with @Identity.",
                            "Annotate exactly one field with @Identity; model a composite identity as one value."));
                }
                final String name = id.value().isEmpty() ? field.getSimpleName().toString() : id.value();
                identity = datatype(field, Datatype.INFERRED)
                        .map(datatype -> new net.skycomposer.semanticgraph.model.Attribute(name, datatype, true))
                        .orElse(identity);
            } else if (attribute != null) {
                final String name = attribute.value().isEmpty() ? field.getSimpleName().toString() : attribute.value();
                datatype(field, attribute.type()).ifPresent(datatype -> {
                    final List<String> values = List.of(attribute.values());
                    final List<String> deprecatedValues = List.of(attribute.deprecatedValues());
                    // [impl -> dsn~enumerations-are-attributes-with-allowed-values~1]
                    Enumerations.problem(datatype, values, deprecatedValues).ifPresent(problem -> this.diagnostics
                            .error(field, ErrorMessage.of("E-SGR-PROC-15", "The attribute " + type.getSimpleName()
                                    + "." + name + " " + problem + ".", "List each allowed value of "
                                    + type.getSimpleName() + "." + name + " once, as a literal of " + datatype
                                    + ", in @Attribute(values = ...), and deprecate only values it lists.")));
                    attributes.add(new net.skycomposer.semanticgraph.model.Attribute(name, datatype,
                            attribute.required(), deprecatedSince(field), attribute.replacedBy(), values,
                            deprecatedValues));
                });
            } else if (relation != null) {
                relation(type, field, relation).ifPresent(relations::add);
            } else if (field.getAnnotation(AggregateVersion.class) != null) {
                // [impl -> dsn~idempotency-keys-from-the-aggregates-identity-and-version~1]
                final String kind = field.asType().toString();
                if (!version.isEmpty() || !"long".equals(kind) && !"java.lang.Long".equals(kind)) {
                    this.diagnostics.error(field, ErrorMessage.of("E-SGR-PROC-12", "The field " + type
                            .getQualifiedName() + "." + field.getSimpleName() + " is annotated with @AggregateVersion"
                            + " but is " + (version.isEmpty() ? "no long" : "the second version of the class") + ".",
                            "Annotate one long field of the aggregate with @AggregateVersion."));
                } else {
                    version = field.getSimpleName().toString();
                    attributes.add(new net.skycomposer.semanticgraph.model.Attribute(version, Datatype.BIGINT, true));
                }
            }
        }
        return new Members(identity, attributes, relations, version);
    }

    private List<VariableElement> fields(final TypeElement type) {
        final List<VariableElement> fields = new ArrayList<>();
        final TypeMirror superclass = type.getSuperclass();
        if (superclass.getKind() == TypeKind.DECLARED) {
            final TypeElement parent = (TypeElement) this.types.asElement(superclass);
            if (!parent.getQualifiedName().contentEquals("java.lang.Object")
                    && !parent.getQualifiedName().contentEquals("java.lang.Record")) {
                fields.addAll(fields(parent));
            }
        }
        for (final VariableElement field : ElementFilter.fieldsIn(type.getEnclosedElements())) {
            if (!field.getModifiers().contains(Modifier.STATIC)) {
                fields.add(field);
            }
        }
        return fields;
    }

    private Optional<Relationship> relation(final TypeElement type, final VariableElement field,
            final Relation relation) {
        final String member = type.getSimpleName() + "." + field.getSimpleName();
        final TypeMirror fieldType = field.asType();
        final boolean collection = isCollection(fieldType);
        TypeMirror targetType = fieldType;
        if (collection) {
            final List<? extends TypeMirror> arguments = ((DeclaredType) fieldType).getTypeArguments();
            targetType = arguments.isEmpty() ? null : arguments.getFirst();
        }
        final Element target = targetType == null ? null : this.types.asElement(targetType);
        final Optional<String> targetName = target instanceof final TypeElement targetElement
                ? conceptName(targetElement)
                : Optional.empty();
        if (targetName.isEmpty()) {
            this.diagnostics.error(field, ErrorMessage.of("E-SGR-PROC-3", "The relationship " + member
                    + " points to " + (targetType == null ? "a raw collection" : targetType)
                    + ", which is no concept.",
                    "Annotate the target class with @Aggregate, @DomainEntity, @ValueObject, or @Concept, "
                            + "or use @Attribute for a value."));
            return Optional.empty();
        }
        Cardinality cardinality = relation.cardinality();
        if (cardinality == Cardinality.INFERRED) {
            cardinality = collection ? Cardinality.MANY : Cardinality.OPTIONAL;
        } else if (collection != (cardinality == Cardinality.MANY)) {
            this.diagnostics.error(field, ErrorMessage.of("E-SGR-PROC-7", "The relationship " + member
                    + " has the cardinality " + cardinality + " but its field is " + (collection ? "" : "no ")
                    + "collection.", "Use a collection for MANY and a single reference otherwise."));
            return Optional.empty();
        }
        final String name = relation.value().isEmpty() ? field.getSimpleName().toString() : relation.value();
        return Optional.of(new Relationship(name, targetName.get(), cardinality, relation.inverse(),
                relation.transitive(), relation.symmetric(), deprecatedSince(field), relation.replacedBy()));
    }

    /**
     * @return the version since which a field is {@code @Deprecated(forRemoval = true)}, {@code unspecified} without
     *         {@code since}; empty when it is not deprecated for removal
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    private static String deprecatedSince(final VariableElement field) {
        final Deprecated deprecated = field.getAnnotation(Deprecated.class);
        if (deprecated == null || !deprecated.forRemoval()) {
            return "";
        }
        return deprecated.since().isBlank() ? "unspecified" : deprecated.since();
    }

    private boolean isCollection(final TypeMirror type) {
        final TypeElement collection = this.environment.getElementUtils().getTypeElement("java.util.Collection");
        return type.getKind() == TypeKind.DECLARED
                && this.types.isAssignable(this.types.erasure(type), this.types.erasure(collection.asType()));
    }

    private Optional<Datatype> datatype(final VariableElement field, final Datatype declared) {
        if (declared != Datatype.INFERRED) {
            return Optional.of(declared);
        }
        final Optional<Datatype> inferred = infer(field.asType());
        if (inferred.isEmpty()) {
            this.diagnostics.error(field, ErrorMessage.of("E-SGR-PROC-2", "The field "
                    + field.getEnclosingElement().getSimpleName() + "." + field.getSimpleName() + " has the type "
                    + field.asType() + ", whose datatype cannot be inferred.",
                    "Use one of " + SUPPORTED_TYPES + ", or name the datatype with @Attribute(type = ...)."));
        }
        return inferred;
    }

    private Optional<Datatype> infer(final TypeMirror type) {
        return switch (type.getKind()) {
        case INT, SHORT, BYTE -> Optional.of(Datatype.INTEGER);
        case LONG -> Optional.of(Datatype.BIGINT);
        case DOUBLE, FLOAT -> Optional.of(Datatype.DOUBLE);
        case BOOLEAN -> Optional.of(Datatype.BOOLEAN);
        case CHAR -> Optional.of(Datatype.TEXT);
        case DECLARED -> inferDeclared((TypeElement) this.types.asElement(type));
        default -> Optional.empty();
        };
    }

    private static Optional<Datatype> inferDeclared(final TypeElement element) {
        if (element.getKind() == ElementKind.ENUM) {
            return Optional.of(Datatype.TEXT);
        }
        return Optional.ofNullable(switch (element.getQualifiedName().toString()) {
        case "java.lang.String", "java.lang.Character" -> Datatype.TEXT;
        case "java.lang.Integer", "java.lang.Short", "java.lang.Byte" -> Datatype.INTEGER;
        case "java.lang.Long", "java.math.BigInteger" -> Datatype.BIGINT;
        case "java.lang.Double", "java.lang.Float" -> Datatype.DOUBLE;
        case "java.math.BigDecimal" -> Datatype.DECIMAL;
        case "java.lang.Boolean" -> Datatype.BOOLEAN;
        case "java.time.LocalDate" -> Datatype.DATE;
        case "java.time.Instant", "java.time.OffsetDateTime", "java.time.LocalDateTime", "java.time.ZonedDateTime" ->
            Datatype.TIMESTAMP;
        case "java.util.UUID" -> Datatype.UUID;
        default -> null;
        });
    }

    /** The concept name of an annotated class: the value of its annotation, or its simple name. */
    private Optional<String> conceptName(final TypeElement type) {
        if (!this.concepts.containsKey(type.getQualifiedName().toString())) {
            return Optional.empty();
        }
        for (final String value : List.of(value(type.getAnnotation(Aggregate.class)),
                value(type.getAnnotation(DomainEntity.class)), value(type.getAnnotation(ValueObject.class)),
                value(type.getAnnotation(Concept.class)))) {
            if (!value.isEmpty()) {
                return Optional.of(value);
            }
        }
        return Optional.of(type.getSimpleName().toString());
    }

    private static String value(final Object annotation) {
        return switch (annotation) {
        case null -> "";
        case final Aggregate aggregate -> aggregate.value();
        case final DomainEntity entity -> entity.value();
        case final ValueObject valueObject -> valueObject.value();
        case final Concept concept -> concept.value();
        default -> "";
        };
    }

    /** The classes of a {@code Class} or {@code Class[]} attribute, read from the annotation mirror. */
    private List<TypeElement> classValues(final Element element, final Class<?> annotation, final String attribute) {
        final List<TypeElement> classes = new ArrayList<>();
        for (final AnnotationMirror mirror : element.getAnnotationMirrors()) {
            if (!((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName()
                    .contentEquals(annotation.getCanonicalName())) {
                continue;
            }
            for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : mirror
                    .getElementValues().entrySet()) {
                if (entry.getKey().getSimpleName().contentEquals(attribute)) {
                    addClasses(entry.getValue().getValue(), classes);
                }
            }
        }
        return classes;
    }

    private void addClasses(final Object value, final List<TypeElement> classes) {
        if (value instanceof final TypeMirror mirror && this.types.asElement(mirror) instanceof final TypeElement type) {
            classes.add(type);
        } else if (value instanceof final List<?> values) {
            for (final Object item : values) {
                addClasses(((AnnotationValue) item).getValue(), classes);
            }
        }
    }
}
