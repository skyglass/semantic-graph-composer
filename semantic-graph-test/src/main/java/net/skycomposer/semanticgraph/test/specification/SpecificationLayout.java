package net.skycomposer.semanticgraph.test.specification;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Checks the layout of the library's specification (ADR-12): every requirement folder
 * {@code design/domain/<context>/requirements/<requirement>/} is indexed with each of its use cases in
 * {@code system_requirements.md} and in its context's {@code feature.md}, every indexed link leads to a file, and every
 * feature file parses; and that every scenario that is not {@code @pending} needs an acceptance test (ADR-13).
 */
public final class SpecificationLayout {
    private static final Pattern LINK = Pattern.compile("\\]\\(([^)#]+)\\)");

    private final Path doc;

    private SpecificationLayout(final Path doc) {
        this.doc = doc;
    }

    /**
     * @param doc the {@code doc} folder with {@code system_requirements.md} and {@code design/domain/}
     * @return the check of its layout
     */
    public static SpecificationLayout of(final Path doc) {
        return new SpecificationLayout(doc);
    }

    // [impl -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    // [impl -> dsn~scenarios-proven-by-cucumber~1]
    /** @return every problem found, as {@code E-SGR-SPEC-n} messages; empty when the layout passes */
    public List<String> problems() {
        final List<String> problems = new ArrayList<>();
        final Path index = this.doc.resolve("system_requirements.md");
        final String indexText = read(index);
        problems.addAll(brokenLinks(index, indexText));
        for (final Path context : folders(this.doc.resolve("design/domain"))) {
            final Path feature = context.resolve("feature.md");
            final String featureText = Files.isRegularFile(feature) ? read(feature) : "";
            problems.addAll(brokenLinks(feature, featureText));
            for (final Path requirement : folders(context.resolve("requirements"))) {
                final String name = requirement.getFileName().toString();
                final String path = this.doc.relativize(requirement).toString().replace('\\', '/');
                if (!indexText.contains("req~" + name + "~") || !indexText.contains(path + "/requirement.md")) {
                    problems.add(ErrorMessage.of("E-SGR-SPEC-8", "The requirement " + name + " is not indexed in "
                            + index + ".", "Add its row, with a link to " + path + "/requirement.md, to the"
                                    + " requirements table."));
                }
                if (!featureText.contains("req~" + name + "~")) {
                    problems.add(ErrorMessage.of("E-SGR-SPEC-9", "The requirement " + name + " is missing in "
                            + feature + ".", "Add its row to the feature's requirements table."));
                }
                for (final Path useCase : folders(requirement)) {
                    final String useCaseName = useCase.getFileName().toString();
                    if (!featureText.contains("requirements/" + name + "/" + useCaseName + "/scenarios.feature")
                            || !indexText.contains("`" + useCaseName + "`")) {
                        problems.add(ErrorMessage.of("E-SGR-SPEC-9", "The use case " + useCaseName + " of "
                                + name + " is missing in " + feature + " or " + index + ".", "Name it in the"
                                        + " requirement's row of both tables, with a link to its scenarios."));
                    }
                }
            }
        }
        for (final FeatureFile feature : FeatureFile.below(this.doc)) {
            feature.problem().ifPresent(problems::add);
            for (final FeatureFile.ScenarioLinks scenario : feature.scenarios()) {
                if (!scenario.pending() && !scenario.needs().contains("at")) {
                    problems.add(ErrorMessage.of("E-SGR-SPEC-10", "The scenario " + scenario.describe(feature
                            .file()) + " runs but does not need an acceptance test.", "Add '# Needs: at' above it"
                                    + " and tag its @When step with [at -> scn~...], or tag it @pending."));
                }
            }
        }
        return problems;
    }

    /**
     * Fails when the layout has a problem.
     *
     * @throws SemanticGraphException with every problem, one per line
     */
    public void verify() {
        final List<String> problems = problems();
        if (!problems.isEmpty()) {
            throw new SemanticGraphException(String.join("\n", problems));
        }
    }

    private static List<String> brokenLinks(final Path file, final String text) {
        final List<String> problems = new ArrayList<>();
        final Matcher link = LINK.matcher(text);
        while (link.find()) {
            final String target = link.group(1);
            if (target.contains("://") || target.isBlank()) {
                continue;
            }
            if (!Files.exists(file.getParent().resolve(target))) {
                problems.add(ErrorMessage.of("E-SGR-SPEC-9", "The link " + target + " in " + file
                        + " leads to nothing.", "Correct the link, or create the file it names."));
            }
        }
        return problems;
    }

    private static List<Path> folders(final Path parent) {
        if (!Files.isDirectory(parent)) {
            return List.of();
        }
        try (Stream<Path> children = Files.list(parent)) {
            return children.filter(Files::isDirectory).sorted().toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
