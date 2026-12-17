package net.skycomposer.semanticgraph.spring;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The deprecated members the client's release still uses, from the uses file the build writes for every release
 * ({@code META-INF/semantic-graph/releases/uses-<release>.json}, ADR-23). A deprecated attribute the release no longer
 * uses is left out of its statements, so the next release may drop its column while this one still runs (ADR-24).
 *
 * @param release the client's release, the highest of its uses files
 * @param used    the deprecated members it still uses, as {@code <Concept>.<member>}
 */
public record ReleaseUses(String release, Set<String> used) {
    /** Where the build puts the uses files. */
    public static final String LOCATION = "classpath*:META-INF/semantic-graph/releases/uses-*.json";

    private static final Pattern FILE = Pattern.compile("uses-(\\d+)\\.json");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** @param used the deprecated members the release still uses */
    public ReleaseUses {
        used = Set.copyOf(used);
    }

    /**
     * @param classLoader the class loader of the client's classes
     * @return the uses of the client's release; empty when the build wrote no uses file, so every attribute stays in
     *         the statements
     */
    public static Optional<ReleaseUses> of(final ClassLoader classLoader) {
        try {
            final Resource[] files = new PathMatchingResourcePatternResolver(classLoader).getResources(LOCATION);
            return Stream.of(files).filter(file -> release(file).isPresent())
                    .max(Comparator.comparingLong(file -> release(file).orElseThrow())).map(ReleaseUses::read);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param concept an aggregate
     * @return its attributes deprecated for removal that the release no longer uses
     */
    // [impl -> dsn~every-model-version-switches-without-a-pause~1]
    public Set<String> leftOut(final Concept concept) {
        final Set<String> leftOut = new LinkedHashSet<>();
        for (final Attribute attribute : concept.attributes()) {
            if (attribute.deprecated() && !this.used.contains(concept.name() + "." + attribute.name())) {
                leftOut.add(attribute.name());
            }
        }
        return leftOut;
    }

    private static Optional<Long> release(final Resource file) {
        final Matcher matcher = FILE.matcher(String.valueOf(file.getFilename()));
        return matcher.matches() ? Optional.of(Long.parseLong(matcher.group(1))) : Optional.empty();
    }

    private static ReleaseUses read(final Resource file) {
        try (InputStream in = file.getInputStream()) {
            final JsonNode uses = JSON.readTree(in);
            final Set<String> used = new LinkedHashSet<>();
            for (final Map.Entry<String, JsonNode> member : uses.path("uses").properties()) {
                used.add(member.getKey());
            }
            return new ReleaseUses(uses.path("release").asString(), used);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
