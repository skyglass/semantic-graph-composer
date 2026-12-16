package net.skycomposer.semanticgraph.processor;

import java.io.IOException;
import java.io.Writer;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.StandardLocation;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.Concept;
import net.skycomposer.semanticgraph.annotation.DomainEntity;
import net.skycomposer.semanticgraph.annotation.DomainEvent;
import net.skycomposer.semanticgraph.annotation.Ontology;
import net.skycomposer.semanticgraph.annotation.ValueObject;
import net.skycomposer.semanticgraph.model.EventType;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;
import net.skycomposer.semanticgraph.model.SemanticModelValidator;
import net.skycomposer.semanticgraph.model.owl.TurtleWriter;

/**
 * Compiles the annotated classes of an application into its semantic model at build time (ADR-3). It collects the
 * concepts and events of every round and, in the last round, validates the model and writes it as
 * {@link SemanticModel#RESOURCE} and its ontology as {@link SemanticModel#ONTOLOGY_RESOURCE}. A model that cannot be
 * stored or translated fails the build with errors that name the class, the member, and what to change.
 *
 * <p>Options: {@code -Asemanticgraph.namespace=<iri>} and {@code -Asemanticgraph.prefix=<prefix>}, used when no
 * package is annotated with {@link Ontology}.
 */
@SupportedAnnotationTypes("net.skycomposer.semanticgraph.annotation.*")
@SupportedOptions({ SemanticModelProcessor.NAMESPACE_OPTION, SemanticModelProcessor.PREFIX_OPTION })
public final class SemanticModelProcessor extends AbstractProcessor {
    /** The option that names the namespace IRI when no package is annotated with {@link Ontology}. */
    public static final String NAMESPACE_OPTION = "semanticgraph.namespace";
    /** The option that names the namespace prefix when no package is annotated with {@link Ontology}. */
    public static final String PREFIX_OPTION = "semanticgraph.prefix";

    private static final List<Class<? extends Annotation>> CONCEPT_ANNOTATIONS = List.of(Aggregate.class,
            DomainEntity.class, ValueObject.class, Concept.class);

    private final Set<String> conceptTypes = new LinkedHashSet<>();
    private final Set<String> eventTypes = new LinkedHashSet<>();
    private final Set<String> ontologyPackages = new LinkedHashSet<>();

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(final Set<? extends TypeElement> annotations, final RoundEnvironment round) {
        for (final Class<? extends Annotation> annotation : CONCEPT_ANNOTATIONS) {
            collectTypes(round.getElementsAnnotatedWith(annotation), this.conceptTypes);
        }
        collectTypes(round.getElementsAnnotatedWith(DomainEvent.class), this.eventTypes);
        for (final Element element : round.getElementsAnnotatedWith(Ontology.class)) {
            if (element instanceof final PackageElement pkg) {
                this.ontologyPackages.add(pkg.getQualifiedName().toString());
            }
        }
        if (round.processingOver() && !this.conceptTypes.isEmpty()) {
            compile();
        }
        return false;
    }

    private static void collectTypes(final Set<? extends Element> elements, final Set<String> into) {
        for (final Element element : elements) {
            if (element instanceof final TypeElement type) {
                into.add(type.getQualifiedName().toString());
            }
        }
    }

    // [impl -> dsn~semantic-model-compiled-at-build-time~1]
    private void compile() {
        final Map<String, TypeElement> concepts = types(this.conceptTypes);
        final Diagnostics diagnostics = new Diagnostics();
        final ModelReader reader = new ModelReader(this.processingEnv, concepts, diagnostics);
        final List<net.skycomposer.semanticgraph.model.Concept> read = concepts.values().stream()
                .map(reader::concept).filter(Objects::nonNull).toList();
        final List<EventType> events = types(this.eventTypes).values().stream().map(reader::event)
                .filter(Objects::nonNull).toList();
        final Namespaces.Namespace namespace = new Namespaces(this.processingEnv, diagnostics)
                .namespace(packages(this.ontologyPackages), concepts.keySet());
        if (diagnostics.isEmpty()) {
            final SemanticModel model = new SemanticModel(namespace.iri(), namespace.prefix(), read, events);
            SemanticModelValidator.validate(model).forEach(error -> diagnostics.error(null, error));
            if (diagnostics.isEmpty()) {
                write(SemanticModel.RESOURCE, SemanticModelJson.write(model), diagnostics);
                write(SemanticModel.ONTOLOGY_RESOURCE, TurtleWriter.write(model), diagnostics);
            }
        }
        diagnostics.report(this.processingEnv.getMessager());
    }

    private Map<String, TypeElement> types(final Set<String> names) {
        final Map<String, TypeElement> types = new LinkedHashMap<>();
        for (final String name : names) {
            final TypeElement type = this.processingEnv.getElementUtils().getTypeElement(name);
            if (type != null) {
                types.put(name, type);
            }
        }
        return types;
    }

    private List<PackageElement> packages(final Set<String> packages) {
        final List<PackageElement> elements = new ArrayList<>();
        for (final String name : packages) {
            final PackageElement pkg = this.processingEnv.getElementUtils().getPackageElement(name);
            if (pkg != null) {
                elements.add(pkg);
            }
        }
        return elements;
    }

    private void write(final String resource, final String content, final Diagnostics diagnostics) {
        try {
            final FileObject file = this.processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "",
                    resource);
            try (Writer writer = file.openWriter()) {
                writer.write(content);
            }
        } catch (final IOException exception) {
            diagnostics.error(null, "E-SGR-PROC-10: The processor cannot write " + resource + ": "
                    + exception.getMessage() + " Mitigation: check that the build's output directory is writable.");
        }
    }

    /** The errors of one compilation, reported together at its end. */
    static final class Diagnostics {
        private final List<Map.Entry<Element, String>> errors = new ArrayList<>();

        void error(final Element element, final String message) {
            this.errors.add(new java.util.AbstractMap.SimpleEntry<>(element, message));
        }

        boolean isEmpty() {
            return this.errors.isEmpty();
        }

        void report(final javax.annotation.processing.Messager messager) {
            for (final Map.Entry<Element, String> error : this.errors) {
                if (error.getKey() == null) {
                    messager.printMessage(Diagnostic.Kind.ERROR, error.getValue());
                } else {
                    messager.printMessage(Diagnostic.Kind.ERROR, error.getValue(), error.getKey());
                }
            }
        }
    }
}
