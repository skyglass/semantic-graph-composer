package net.skycomposer.semanticgraph.maven;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.BusinessRule;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * The trace from the specification to the code ({@code req~trace-every-concept-from-specification-to-code~1}): the
 * concepts, members, and rules of the domain models against the semantic model the build compiled, and the Java types
 * and paths of a domain model's Code Mapping against the modules that should hold them.
 */
final class SemanticTrace {
    private static final String CODE_MAPPING_HEADER = "| Domain element | Java | Module | Status |";
    private static final Pattern STATUS = Pattern.compile("(IMPLEMENTED|PLANNED|DEPRECATED)(?: \\(.+\\))?");
    private static final Pattern NAMED = Pattern.compile("`([^`]+)`");
    /** A Java type: an annotation's {@code @}, lowercase package segments, the type, nested types, and a member. */
    private static final Pattern TYPE = Pattern.compile(
            "@?(?:[a-z][a-z0-9]*\\.)*([A-Z][A-Za-z0-9]*)(?:\\.[A-Z][a-z][A-Za-z0-9]*)*(?:[#.](?:[a-z][A-Za-z0-9]*|[A-Z][A-Z0-9_]*))?(?:\\(.*\\))?");

    private SemanticTrace() {
    }

    /**
     * @param models   the project's domain models
     * @param compiled the semantic model the build compiled from the annotated classes
     * @return every concept, member, or rule that is in one of them and not in the other, each with its code
     */
    // [impl -> dsn~one-openfasttrace-trace~1]
    static List<String> compare(final List<DomainModel> models, final SemanticModel compiled) {
        final List<String> problems = new ArrayList<>();
        final Map<String, DomainModel.ConceptRow> specified = new LinkedHashMap<>();
        final Map<String, DomainModel> fileOf = new LinkedHashMap<>();
        final Map<String, Set<String>> rulesOf = new LinkedHashMap<>();
        for (final DomainModel model : models) {
            for (final DomainModel.ConceptRow row : model.concepts()) {
                specified.put(row.name(), row);
                fileOf.put(row.name(), model);
            }
            for (final DomainModel.RuleRow rule : model.rules()) {
                rulesOf.computeIfAbsent(rule.concept(), concept -> new LinkedHashSet<>()).add(rule.id());
            }
        }
        for (final Map.Entry<String, DomainModel.ConceptRow> entry : specified.entrySet()) {
            final DomainModel.ConceptRow row = entry.getValue();
            final String where = fileOf.get(entry.getKey()).file() + ":" + row.line();
            final var concept = compiled.concept(row.name());
            if (concept.isEmpty()) {
                problems.add(missing(where, "the concept " + row.name(), "no class is annotated as " + row.name()));
                continue;
            }
            final String type = concept.get().javaType();
            compareNames(problems, where, row.name(), type, "member", specifiedMembers(row),
                    compiledMembers(concept.get()));
            compareNames(problems, where, row.name(), type, "relationship",
                    row.relationships().stream().map(DomainModel.RelationshipCell::name).toList(),
                    concept.get().relations().stream().map(Relationship::name).toList());
            compareNames(problems, where, row.name(), type, "rule",
                    List.copyOf(rulesOf.getOrDefault(row.name(), Set.of())),
                    concept.get().rules().stream().map(BusinessRule::id).toList());
        }
        for (final Concept concept : compiled.concepts()) {
            if (!specified.containsKey(concept.name())) {
                problems.add(extra(concept.javaType(), "the concept " + concept.name()));
            }
        }
        return problems;
    }

    /**
     * @param model the {@code model.md} whose Code Mapping is checked
     * @param shown the file's name in a message
     * @param root  the folder the modules and paths of the Code Mapping are in
     * @return every row that does not follow the Code Mapping's grammar, and every type or path of an
     *         {@code IMPLEMENTED} row that the modules of its row do not have
     */
    // [impl -> dsn~one-openfasttrace-trace~1]
    static List<String> codeMapping(final Path model, final Path shown, final Path root) {
        final List<String> lines;
        try {
            lines = Files.readAllLines(model);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        final List<String> problems = new ArrayList<>();
        boolean inMapping = false;
        boolean header = false;
        for (int i = 0; i < lines.size(); i++) {
            final String line = lines.get(i).strip();
            if (line.startsWith("## ")) {
                inMapping = line.equals("## Code Mapping");
                header = false;
                continue;
            }
            if (!inMapping || !line.startsWith("|") || line.startsWith("|---")) {
                continue;
            }
            final String where = shown + ":" + (i + 1);
            if (!header) {
                header = true;
                if (!line.equals(CODE_MAPPING_HEADER)) {
                    problems.add(grammar(where, "the Code Mapping's header '" + line + "'", "Write the header "
                            + CODE_MAPPING_HEADER));
                    inMapping = false;
                }
                continue;
            }
            final List<String> cells = Arrays.stream(line.substring(1, line.length() - (line.endsWith("|") ? 1 : 0))
                    .split("\\|", -1)).map(String::strip).toList();
            if (cells.size() != 4) {
                problems.add(grammar(where, "the row with " + cells.size() + " cells", "Give the row the columns "
                        + "Domain element, Java, Module, and Status."));
                continue;
            }
            if (!STATUS.matcher(cells.get(3)).matches()) {
                problems.add(grammar(where, "the status '" + cells.get(3) + "'", "Write IMPLEMENTED, PLANNED, or "
                        + "DEPRECATED, optionally followed by the issues in parentheses, such as IMPLEMENTED (GH-15)."));
                continue;
            }
            if (cells.get(3).startsWith("IMPLEMENTED")) {
                implemented(problems, where, cells, root);
            }
        }
        return problems;
    }

    private static void implemented(final List<String> problems, final String where, final List<String> cells,
            final Path root) {
        final List<String> modules = Arrays.stream(cells.get(2).replace("`", "").split(",")).map(String::strip)
                .filter(module -> module.startsWith("semantic-graph-")).toList();
        final Matcher named = NAMED.matcher(cells.get(1));
        while (named.find()) {
            final String name = named.group(1);
            if (name.contains("/")) {
                if (!Files.exists(root.resolve(name))) {
                    problems.add(ErrorMessage.of("E-SGR-GEN-12", where + ": the Code Mapping names the path " + name
                            + ", which does not exist.", "Correct the path, or mark the row PLANNED or DEPRECATED."));
                }
                continue;
            }
            final Matcher type = TYPE.matcher(name);
            if (!type.matches()) {
                problems.add(grammar(where, "the name '" + name + "' of the column Java", "Write a Java type, such "
                        + "as `WorkspaceName` or `owl.TurtleWriter`, or a path with a slash in backticks; write any "
                        + "other name without backticks."));
                continue;
            }
            if (!typeExists(root, modules, type.group(1))) {
                problems.add(ErrorMessage.of("E-SGR-GEN-12", where + ": the Code Mapping names the type " + name
                        + ", which " + (modules.isEmpty() ? "no module has." : "the module " + String.join(", ", modules)
                                + " does not have."),
                        "Correct the name or the module, or mark the row PLANNED or DEPRECATED."));
            }
        }
    }

    private static boolean typeExists(final Path root, final List<String> modules, final String type) {
        final List<Path> folders;
        if (modules.isEmpty()) {
            try (Stream<Path> all = Files.list(root)) {
                folders = all.filter(folder -> folder.getFileName().toString().startsWith("semantic-graph-")).toList();
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        } else {
            folders = modules.stream().map(root::resolve).toList();
        }
        for (final Path folder : folders) {
            for (final String sources : List.of("src/main/java", "src/test/java")) {
                final Path directory = folder.resolve(sources);
                if (Files.isDirectory(directory)) {
                    try (Stream<Path> files = Files.walk(directory)) {
                        if (files.anyMatch(file -> file.getFileName().toString().equals(type + ".java"))) {
                            return true;
                        }
                    } catch (final IOException exception) {
                        throw new UncheckedIOException(exception);
                    }
                }
            }
        }
        return false;
    }

    private static List<String> specifiedMembers(final DomainModel.ConceptRow row) {
        final List<String> members = new ArrayList<>();
        row.identity().ifPresent(identity -> members.add(identity.name()));
        row.attributes().forEach(attribute -> members.add(attribute.name()));
        return members;
    }

    private static List<String> compiledMembers(final Concept concept) {
        final Set<String> members = new LinkedHashSet<>();
        if (concept.identity() != null) {
            members.add(concept.identity().name());
        }
        concept.attributes().stream().map(Attribute::name).forEach(members::add);
        if (!concept.version().isEmpty()) {
            members.add(concept.version());
        }
        return List.copyOf(members);
    }

    private static void compareNames(final List<String> problems, final String where, final String concept,
            final String type, final String kind, final List<String> specified, final List<String> compiled) {
        for (final String name : specified) {
            if (!compiled.contains(name)) {
                problems.add(missing(where, "the " + kind + " " + name + " of " + concept, type + " has no " + kind
                        + " " + name));
            }
        }
        for (final String name : compiled) {
            if (!specified.contains(name)) {
                problems.add(extra(type, "the " + kind + " " + name + " of " + concept));
            }
        }
    }

    private static String missing(final String where, final String what, final String why) {
        return ErrorMessage.of("E-SGR-GEN-9", where + ": the domain model lists " + what + ", but " + why + ".",
                "Generate the model again from the domain model (the generate goal), annotate the class, or remove "
                        + "the row.");
    }

    private static String extra(final String type, final String what) {
        return ErrorMessage.of("E-SGR-GEN-10", "The annotated class " + type + " declares " + what
                + ", which no domain model lists.", "Add it to the domain model's Concepts table or Rules, or remove "
                        + "its annotation.");
    }

    private static String grammar(final String where, final String what, final String mitigation) {
        return ErrorMessage.of("E-SGR-GEN-11", where + ": " + what + " is not in the grammar of a Code Mapping.",
                mitigation);
    }
}
