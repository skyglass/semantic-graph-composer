package net.skycomposer.semanticgraph.test.specification;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import io.cucumber.gherkin.GherkinParser;
import io.cucumber.messages.types.Comment;
import io.cucumber.messages.types.Envelope;
import io.cucumber.messages.types.Feature;
import io.cucumber.messages.types.FeatureChild;
import io.cucumber.messages.types.GherkinDocument;
import io.cucumber.messages.types.Scenario;
import io.cucumber.messages.types.Step;
import io.cucumber.messages.types.Tag;
import net.skycomposer.semanticgraph.model.ErrorMessage;

/**
 * A parsed Gherkin feature file: its scenarios with their tags and the comments above them.
 *
 * @param file      the file
 * @param scenarios its scenarios, in file order
 * @param problem   the parse error, as an {@code E-SGR-SPEC-1} message, when the file does not parse
 */
record FeatureFile(Path file, List<ScenarioLinks> scenarios, Optional<String> problem) {
    private static final GherkinParser PARSER = GherkinParser.builder().includeSource(false).includePickles(false)
            .build();

    /**
     * A scenario and what its comments link it to.
     *
     * @param name      the scenario's title
     * @param line      the line of its {@code Scenario:} keyword
     * @param pending   whether it, its rule, or its feature is tagged {@code @pending}
     * @param criteria  its {@code # Criterion:} entries
     * @param questions its {@code # Question:} entries
     * @param uses      its {@code # Uses:} entries
     * @param needs     its {@code # Needs:} entries
     */
    record ScenarioLinks(String name, long line, boolean pending, List<String> criteria, List<String> questions,
            List<String> uses, List<String> needs) {
        /** @return the scenario as an error message names it */
        String describe(final Path file) {
            return "'" + this.name + "' (" + file + ":" + this.line + ")";
        }
    }

    /**
     * @param root a folder
     * @return every feature file below it, in path order
     */
    static List<FeatureFile> below(final Path root) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(".feature")).sorted().map(FeatureFile::parse)
                    .toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param file a feature file
     * @return its scenarios, or its parse error
     */
    static FeatureFile parse(final Path file) {
        final List<Envelope> envelopes;
        try (Stream<Envelope> parsed = PARSER.parse(file)) {
            envelopes = parsed.toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        final Optional<String> error = envelopes.stream().flatMap(envelope -> envelope.getParseError().stream())
                .findFirst().map(parseError -> ErrorMessage.of("E-SGR-SPEC-1", "The feature file " + file
                        + " does not parse as Gherkin: " + parseError.getMessage() + ".",
                        "Correct the Gherkin syntax at the line the parser names."));
        if (error.isPresent()) {
            return new FeatureFile(file, List.of(), error);
        }
        final GherkinDocument document = envelopes.stream().flatMap(envelope -> envelope.getGherkinDocument()
                .stream()).findFirst().orElseThrow();
        return new FeatureFile(file, document.getFeature().map(feature -> scenarios(feature, document.getComments()))
                .orElse(List.of()), Optional.empty());
    }

    private static List<ScenarioLinks> scenarios(final Feature feature, final List<Comment> comments) {
        final boolean featurePending = pending(feature.getTags());
        final List<Scenario> scenarios = new ArrayList<>();
        final List<Boolean> rulePending = new ArrayList<>();
        for (final FeatureChild child : feature.getChildren()) {
            child.getScenario().ifPresent(scenario -> {
                scenarios.add(scenario);
                rulePending.add(false);
            });
            child.getRule().ifPresent(rule -> rule.getChildren().forEach(ruleChild -> ruleChild.getScenario()
                    .ifPresent(scenario -> {
                        scenarios.add(scenario);
                        rulePending.add(pending(rule.getTags()));
                    })));
        }
        final List<ScenarioLinks> links = new ArrayList<>();
        long previous = feature.getLocation().getLine();
        for (int i = 0; i < scenarios.size(); i++) {
            final Scenario scenario = scenarios.get(i);
            final long line = scenario.getLocation().getLine();
            final long from = previous;
            final List<String> above = comments.stream().filter(comment -> comment.getLocation().getLine() > from
                    && comment.getLocation().getLine() < line).sorted(Comparator.comparing(comment -> comment
                            .getLocation().getLine())).map(comment -> comment.getText().strip()).toList();
            links.add(new ScenarioLinks(scenario.getName(), line, featurePending || rulePending.get(i)
                    || pending(scenario.getTags()), entries(above, "Criterion"), entries(above, "Question"),
                    entries(above, "Uses"), entries(above, "Needs")));
            previous = scenario.getSteps().stream().map(Step::getLocation).mapToLong(location -> location.getLine())
                    .max().orElse(line);
        }
        return links;
    }

    private static boolean pending(final List<Tag> tags) {
        return tags.stream().anyMatch(tag -> tag.getName().equals("@pending"));
    }

    private static List<String> entries(final List<String> comments, final String keyword) {
        final String prefix = "# " + keyword + ":";
        return comments.stream().filter(comment -> comment.startsWith(prefix)).flatMap(comment -> Arrays.stream(
                comment.substring(prefix.length()).split(","))).map(String::strip).filter(entry -> !entry.isEmpty())
                .toList();
    }
}
