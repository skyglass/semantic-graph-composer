package net.skycomposer.semanticgraph.model.query;

import java.util.Map;

import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * A language a client application may ask in: a plugin that only parses its text into one {@link SemanticQuery}, which
 * the database plugin's SQL answers (ADR-42). A plugin is found by {@link java.util.ServiceLoader} through
 * {@link QueryLanguages}.
 */
public interface QueryLanguage {
    /** @return the language's name, such as {@code openCypher} */
    String name();

    /**
     * @param model      the semantic model whose names the text uses
     * @param text       the question in the language
     * @param parameters the values of its named parameters
     * @return the semantic query the text asks
     * @throws net.skycomposer.semanticgraph.model.SemanticGraphException with an {@code E-SGR-TRN} error when the text is
     *                                                                    outside what the language answers
     */
    SemanticQuery parse(SemanticModel model, String text, Map<String, ?> parameters);
}
