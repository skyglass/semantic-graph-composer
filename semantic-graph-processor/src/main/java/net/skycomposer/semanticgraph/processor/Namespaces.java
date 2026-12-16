package net.skycomposer.semanticgraph.processor;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.PackageElement;

import net.skycomposer.semanticgraph.annotation.Ontology;
import net.skycomposer.semanticgraph.model.ErrorMessage;

/** Decides the namespace of the semantic model: from {@link Ontology}, from the options, or from the packages. */
final class Namespaces {
    /** A namespace IRI and its prefix. */
    record Namespace(String iri, String prefix) {
    }

    private final ProcessingEnvironment environment;
    private final SemanticModelProcessor.Diagnostics diagnostics;

    Namespaces(final ProcessingEnvironment environment, final SemanticModelProcessor.Diagnostics diagnostics) {
        this.environment = environment;
        this.diagnostics = diagnostics;
    }

    Namespace namespace(final List<PackageElement> ontologyPackages, final Collection<String> conceptTypes) {
        final List<Namespace> declared = ontologyPackages.stream().map(pkg -> {
            final Ontology ontology = pkg.getAnnotation(Ontology.class);
            final String name = pkg.getQualifiedName().toString();
            return new Namespace(iri(ontology.namespace()),
                    prefix(ontology.prefix().isEmpty() ? lastSegment(name) : ontology.prefix()));
        }).distinct().toList();
        if (declared.size() > 1) {
            this.diagnostics.error(ontologyPackages.get(1), ErrorMessage.of("E-SGR-PROC-9",
                    "The packages of the build declare the ontologies " + declared + ".",
                    "Annotate one package with @Ontology, or build each ontology in its own module."));
        }
        if (!declared.isEmpty()) {
            return declared.getFirst();
        }
        final String common = commonPackage(conceptTypes);
        final String option = this.environment.getOptions().get(SemanticModelProcessor.NAMESPACE_OPTION);
        final String prefixOption = this.environment.getOptions().get(SemanticModelProcessor.PREFIX_OPTION);
        final String prefix = prefix(prefixOption == null ? lastSegment(common) : prefixOption);
        return new Namespace(option == null ? "urn:semantic-graph:" + common + "#" : iri(option), prefix);
    }

    private static String iri(final String namespace) {
        return namespace.endsWith("#") || namespace.endsWith("/") ? namespace : namespace + "#";
    }

    private static String prefix(final String candidate) {
        final String cleaned = candidate.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return cleaned.isEmpty() || !Character.isLetter(cleaned.charAt(0)) ? "domain" : cleaned;
    }

    private static String lastSegment(final String packageName) {
        return packageName.substring(packageName.lastIndexOf('.') + 1);
    }

    private static String commonPackage(final Collection<String> types) {
        String common = null;
        for (final String type : types) {
            final String pkg = type.contains(".") ? type.substring(0, type.lastIndexOf('.')) : "";
            common = common == null ? pkg : commonPrefix(common, pkg);
        }
        return common == null || common.isEmpty() ? "domain" : common;
    }

    private static String commonPrefix(final String a, final String b) {
        final String[] left = a.split("\\.");
        final String[] right = b.split("\\.");
        final StringBuilder common = new StringBuilder();
        for (int i = 0; i < Math.min(left.length, right.length) && left[i].equals(right[i]); i++) {
            common.append(common.isEmpty() ? "" : ".").append(left[i]);
        }
        return common.toString();
    }
}
