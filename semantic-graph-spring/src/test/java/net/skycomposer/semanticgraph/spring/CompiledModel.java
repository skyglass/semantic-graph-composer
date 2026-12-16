package net.skycomposer.semanticgraph.spring;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;

/** A class loader whose class path holds the semantic model a build compiled, as an application's jar does. */
public final class CompiledModel {
    private CompiledModel() {
    }

    /**
     * @param aggregate    the aggregate's name
     * @param identity     its identity
     * @param asynchronous whether it has asynchronous writes
     * @return a class loader with the semantic model of the aggregate
     */
    public static ClassLoader of(final String aggregate, final String identity, final boolean asynchronous) {
        final SemanticModel model = new SemanticModel("urn:semantic-graph:com.example.shop#", "shop",
                List.of(new Concept(aggregate, "com.example.shop." + aggregate, ConceptKind.AGGREGATE, "", "",
                        List.of(), new Attribute(identity, Datatype.TEXT, true),
                        List.of(new Attribute("fullName", Datatype.TEXT, false)), List.of(), List.of(), asynchronous)),
                List.of());
        try {
            final Path root = Files.createTempDirectory("semantic-graph-spring");
            final Path resource = root.resolve(SemanticModel.RESOURCE);
            Files.createDirectories(resource.getParent());
            Files.writeString(resource, SemanticModelJson.write(model));
            return new URLClassLoader(new URL[] { root.toUri().toURL() }, CompiledModel.class.getClassLoader());
        } catch (final MalformedURLException exception) {
            throw new IllegalStateException(exception);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
