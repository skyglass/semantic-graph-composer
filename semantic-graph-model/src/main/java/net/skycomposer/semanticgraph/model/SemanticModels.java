package net.skycomposer.semanticgraph.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Loads the semantic model that the build put into the jars of the application. */
public final class SemanticModels {
    private SemanticModels() {
    }

    /**
     * Loads and merges every {@link SemanticModel#RESOURCE} of the class path; the first one names the namespace.
     *
     * @param classLoader the application's class loader
     * @return the merged semantic model, or an {@link SemanticModel#empty() empty} one when the class path has none
     * @throws SemanticGraphException {@code E-SGR-MOD-10} when the merged model is not valid
     */
    public static SemanticModel load(final ClassLoader classLoader) {
        final List<SemanticModel> models = new ArrayList<>();
        try {
            for (final URL url : Collections.list(classLoader.getResources(SemanticModel.RESOURCE))) {
                try (InputStream in = url.openStream()) {
                    models.add(SemanticModelJson.read(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                }
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        if (models.isEmpty()) {
            return SemanticModel.empty();
        }
        final SemanticModel first = models.getFirst();
        final SemanticModel merged = new SemanticModel(first.namespace(), first.prefix(),
                models.stream().flatMap(model -> model.concepts().stream()).toList(),
                models.stream().flatMap(model -> model.events().stream()).toList());
        final List<String> errors = SemanticModelValidator.validate(merged);
        if (!errors.isEmpty()) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-MOD-10",
                    "The semantic models of the class path do not fit together: " + String.join(" ", errors),
                    "Give the concepts of different jars different names, or build them as one model."));
        }
        return merged;
    }
}
