package net.skycomposer.semanticgraph.spring;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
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
     * The schema generation of the release before the client's, whose instances may still run during a rollout
     * (ADR-24), from the released model files of the client's class path ({@code releases/model-<version>.json}).
     *
     * @param classLoader the class loader of the client's classes
     * @return the highest schema generation of the release before the newest one; empty when the class path has no
     *         earlier release, so no instance of one runs
     */
    // [impl -> dsn~released-models-keep-their-schema-generation~1]
    public static java.util.OptionalInt previousGeneration(final ClassLoader classLoader) {
        final Map<Long, Integer> generations = new java.util.TreeMap<>();
        try {
            for (final Resource file : new PathMatchingResourcePatternResolver(classLoader).getResources(
                    "classpath*:META-INF/semantic-graph/releases/model-*.json")) {
                try (InputStream in = file.getInputStream()) {
                    final JsonNode released = JSON.readTree(in);
                    final String release = released.path("release").asString("");
                    if (release.matches("\\d+")) {
                        final int generation = released.path("schemaGeneration").asInt(1);
                        generations.merge(Long.parseLong(release), generation, Math::max);
                    }
                }
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        final List<Integer> ordered = List.copyOf(generations.values());
        return ordered.size() < 2 ? java.util.OptionalInt.empty() : java.util.OptionalInt.of(ordered.get(ordered
                .size() - 2));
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
