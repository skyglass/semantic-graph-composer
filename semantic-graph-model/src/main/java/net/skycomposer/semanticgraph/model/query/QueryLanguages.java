package net.skycomposer.semanticgraph.model.query;

import java.util.List;
import java.util.ServiceLoader;
import java.util.stream.Collectors;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/** The query languages on the class path (ADR-42). */
public final class QueryLanguages {
    private QueryLanguages() {
    }

    /**
     * @param name        the language's name, such as {@code openCypher}
     * @param classLoader the class loader whose class path holds the language plugins
     * @return the language of that name
     * @throws SemanticGraphException {@code E-SGR-TRN-12} when no plugin on the class path has that name
     */
    // [impl -> dsn~graph-queries-in-a-subset-of-opencypher-translated-into-the-sql-of-each-database~1]
    public static QueryLanguage named(final String name, final ClassLoader classLoader) {
        final List<QueryLanguage> languages = ServiceLoader.load(QueryLanguage.class, classLoader).stream()
                .map(ServiceLoader.Provider::get).toList();
        return languages.stream().filter(language -> language.name().equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new SemanticGraphException(ErrorMessage.of("E-SGR-TRN-12", "No query language named "
                        + name + " is on the class path; it has " + (languages.isEmpty() ? "none"
                                : languages.stream().map(QueryLanguage::name).collect(Collectors.joining(", ")))
                        + ".", "Add the language's module, such as semantic-graph-opencypher, as a dependency of the"
                                + " application, or ask in a language on the class path.")));
    }
}
