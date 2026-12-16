package net.skycomposer.semanticgraph.model;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** The JSON form of a semantic model, which the build puts into the application's jar ({@link SemanticModel#RESOURCE}). */
public final class SemanticModelJson {
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private SemanticModelJson() {
    }

    /**
     * @param model a semantic model
     * @return its JSON form
     */
    // [impl -> dsn~semantic-model-compiled-at-build-time~1]
    public static String write(final SemanticModel model) {
        return JSON.writeValueAsString(model);
    }

    /**
     * @param json the JSON form of a semantic model
     * @return the semantic model
     */
    public static SemanticModel read(final String json) {
        return JSON.readValue(json, SemanticModel.class);
    }
}
