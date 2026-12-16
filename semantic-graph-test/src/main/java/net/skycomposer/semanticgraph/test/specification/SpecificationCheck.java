package net.skycomposer.semanticgraph.test.specification;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * Checks that a specification is derived from its backlog in the words of its domain model: every acceptance
 * criterion and competency question of a backlog issue has a scenario that names it ({@code # Criterion: <issue>/<n>},
 * {@code # Question: <issue>/<n>}), and every concept, attribute, and relationship a scenario uses
 * ({@code # Uses: Customer, Account.paidTo}) is in the {@code ## Concepts} table of a {@code model.md}.
 *
 * <pre>{@code
 * SpecificationCheck.of(Path.of("doc/backlog"), Path.of("doc/specification"), Path.of("doc/model.md")).verify();
 * }</pre>
 */
public final class SpecificationCheck {
    private static final Pattern BACKLOG_FILE = Pattern.compile("(?:[0-9]+(?:\\.[0-9]+)*-)?(.+)\\.md");
    private static final Pattern BACKTICKED = Pattern.compile("`([A-Za-z_][A-Za-z0-9_]*)`");

    private final Map<String, String> criteria;
    private final Map<String, String> questions;
    private final Map<String, Set<String>> concepts;
    private final List<FeatureFile> features;

    private SpecificationCheck(final Map<String, String> criteria, final Map<String, String> questions,
            final Map<String, Set<String>> concepts, final List<FeatureFile> features) {
        this.criteria = criteria;
        this.questions = questions;
        this.concepts = concepts;
        this.features = features;
    }

    /**
     * @param backlog   the folder of the backlog issues ({@code <number>-<issue>.md})
     * @param scenarios the folder below which the {@code .feature} files are
     * @param models    the {@code model.md} files with a {@code ## Concepts} table
     * @return the check of that specification
     */
    public static SpecificationCheck of(final Path backlog, final Path scenarios, final Path... models) {
        final Map<String, String> criteria = new LinkedHashMap<>();
        final Map<String, String> questions = new LinkedHashMap<>();
        for (final Path issue : markdown(backlog)) {
            final Matcher name = BACKLOG_FILE.matcher(issue.getFileName().toString());
            if (!name.matches()) {
                continue;
            }
            final List<String> lines = lines(issue);
            numbered(name.group(1), bullets(lines, "Acceptance Criteria"), criteria);
            numbered(name.group(1), bullets(lines, "Competency Questions"), questions);
        }
        final Map<String, Set<String>> concepts = new HashMap<>();
        for (final Path model : models) {
            concepts(lines(model), concepts);
        }
        return new SpecificationCheck(criteria, questions, concepts, FeatureFile.below(scenarios));
    }

    /** @return every problem found, as {@code E-SGR-SPEC-n} messages; empty when the specification passes */
    public List<String> problems() {
        final List<String> problems = new ArrayList<>();
        final Set<String> namedCriteria = new HashSet<>();
        final Set<String> namedQuestions = new HashSet<>();
        for (final FeatureFile feature : this.features) {
            feature.problem().ifPresent(problems::add);
            for (final FeatureFile.ScenarioLinks scenario : feature.scenarios()) {
                final String described = scenario.describe(feature.file());
                for (final String criterion : scenario.criteria()) {
                    namedCriteria.add(criterion);
                    if (!this.criteria.containsKey(criterion)) {
                        problems.add(ErrorMessage.of("E-SGR-SPEC-3", "The scenario " + described
                                + " names the acceptance criterion " + criterion + ", which no backlog issue has.",
                                "Name an existing criterion as <issue>/<n>, the issue's file name without its number"
                                        + " and the criterion's position in its list."));
                    }
                }
                for (final String question : scenario.questions()) {
                    namedQuestions.add(question);
                    if (!this.questions.containsKey(question)) {
                        problems.add(ErrorMessage.of("E-SGR-SPEC-5", "The scenario " + described
                                + " names the competency question " + question + ", which no backlog issue has.",
                                "Name an existing question as <issue>/<n> of the issue's '## Competency Questions'."));
                    }
                }
                scenario.uses().forEach(used -> uses(used, described).ifPresent(problems::add));
            }
        }
        this.criteria.forEach((criterion, text) -> {
            if (!namedCriteria.contains(criterion)) {
                problems.add(ErrorMessage.of("E-SGR-SPEC-2", "The acceptance criterion " + criterion + " (\""
                        + text + "\") has no scenario.", "Derive a scenario from it and name it in a '# Criterion: "
                                + criterion + "' comment above the scenario."));
            }
        });
        this.questions.forEach((question, text) -> {
            if (!namedQuestions.contains(question)) {
                problems.add(ErrorMessage.of("E-SGR-SPEC-4", "The competency question " + question + " (\"" + text
                        + "\") has no scenario.", "Answer it in a scenario with test data, and name it in a"
                                + " '# Question: " + question + "' comment above the scenario."));
            }
        });
        return problems;
    }

    /**
     * Fails when the specification has a problem.
     *
     * @throws SemanticGraphException with every problem, one per line
     */
    public void verify() {
        final List<String> problems = problems();
        if (!problems.isEmpty()) {
            throw new SemanticGraphException(String.join("\n", problems));
        }
    }

    private java.util.Optional<String> uses(final String used, final String described) {
        final int dot = used.indexOf('.');
        final String concept = dot < 0 ? used : used.substring(0, dot);
        if (!this.concepts.containsKey(concept)) {
            return java.util.Optional.of(ErrorMessage.of("E-SGR-SPEC-6", "The scenario " + described
                    + " uses the concept " + concept + ", which the domain model lacks.", "Add " + concept
                            + " to the '## Concepts' table of model.md, or use a concept the model has."));
        }
        final String member = dot < 0 ? null : used.substring(dot + 1);
        if (member != null && !this.concepts.get(concept).contains(member)) {
            return java.util.Optional.of(ErrorMessage.of("E-SGR-SPEC-7", "The scenario " + described + " uses "
                    + used + ", but the concept " + concept + " has no attribute or relationship " + member + ".",
                    "Add " + member + " to " + concept + " in model.md, or use one of " + this.concepts.get(concept)
                            .stream().sorted().toList() + "."));
        }
        return java.util.Optional.empty();
    }

    private static void numbered(final String issue, final List<String> items, final Map<String, String> into) {
        for (int i = 0; i < items.size(); i++) {
            into.put(issue + "/" + (i + 1), items.get(i));
        }
    }

    /** @return the bullets of a section, each with its continuation lines */
    private static List<String> bullets(final List<String> lines, final String section) {
        final List<String> bullets = new ArrayList<>();
        boolean inside = false;
        for (final String line : lines) {
            if (line.startsWith("## ")) {
                inside = line.substring(3).strip().equals(section);
            } else if (inside && line.startsWith("* ")) {
                bullets.add(line.substring(2).strip());
            } else if (inside && !bullets.isEmpty() && line.startsWith("  ") && !line.isBlank()) {
                bullets.set(bullets.size() - 1, bullets.getLast() + " " + line.strip());
            }
        }
        return bullets;
    }

    /** Reads the {@code ## Concepts} table: the concept in the first column, its members backticked in the others. */
    private static void concepts(final List<String> lines, final Map<String, Set<String>> into) {
        boolean inside = false;
        for (final String line : lines) {
            if (line.startsWith("## ")) {
                inside = line.substring(3).strip().equals("Concepts");
            } else if (inside && line.startsWith("|") && !line.startsWith("|---") && !line.startsWith("| Concept |")) {
                final String[] cells = line.split("\\|");
                if (cells.length < 2) {
                    continue;
                }
                final String concept = cells[1].replace("`", "").strip();
                final Set<String> members = into.computeIfAbsent(concept, key -> new HashSet<>());
                for (int i = 2; i < cells.length; i++) {
                    final Matcher member = BACKTICKED.matcher(cells[i]);
                    while (member.find()) {
                        members.add(member.group(1));
                    }
                }
            }
        }
    }

    private static List<Path> markdown(final Path folder) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".md")).sorted().toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static List<String> lines(final Path file) {
        try {
            return Files.readAllLines(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
