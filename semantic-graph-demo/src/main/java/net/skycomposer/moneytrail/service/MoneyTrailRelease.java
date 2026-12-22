package net.skycomposer.moneytrail.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModelJson;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One released version of Money Trail, from the files its build released ({@code META-INF/semantic-graph/releases}):
 * release {@code n} is semantic model {@code 1.(n-1)} and Flyway version {@code n}.
 *
 * @param release          the release, such as {@code 1}
 * @param model            its semantic model
 * @param schemaGeneration the generation of the library's schema it was released with
 */
public record MoneyTrailRelease(String release, SemanticModel model, int schemaGeneration) {
    /** The newest release of Money Trail. */
    public static final String NEWEST = "3";

    /**
     * @param release the release, such as {@code 1}
     * @return the released version
     * @throws IllegalArgumentException when Money Trail has no such release
     */
    public static MoneyTrailRelease of(final String release) {
        final int number;
        try {
            number = Integer.parseInt(release);
        } catch (final NumberFormatException exception) {
            throw unknown(release);
        }
        final String file = "META-INF/semantic-graph/releases/model-1." + (number - 1) + ".json";
        try (InputStream in = MoneyTrailRelease.class.getClassLoader().getResourceAsStream(file)) {
            if (number < 1 || in == null) {
                throw unknown(release);
            }
            final JsonNode released = JsonMapper.builder().build().readTree(in);
            return new MoneyTrailRelease(release, SemanticModelJson.read(released.get("model").toString()),
                    released.hasNonNull("schemaGeneration") ? released.get("schemaGeneration").asInt() : 1);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** @return the last Flyway version this release applies */
    public String lastMigration() {
        return this.release;
    }

    private static IllegalArgumentException unknown(final String release) {
        return new IllegalArgumentException("Money Trail has no release '" + release + "': set money-trail.release to 1 or "
                + NEWEST + ".");
    }
}
