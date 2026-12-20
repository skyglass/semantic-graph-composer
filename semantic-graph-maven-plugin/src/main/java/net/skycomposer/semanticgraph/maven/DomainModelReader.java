package net.skycomposer.semanticgraph.maven;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.semanticgraph.maven.DomainModel.ConceptRow;
import net.skycomposer.semanticgraph.maven.DomainModel.EventRow;
import net.skycomposer.semanticgraph.maven.DomainModel.Field;
import net.skycomposer.semanticgraph.maven.DomainModel.Kind;
import net.skycomposer.semanticgraph.maven.DomainModel.Multiplicity;
import net.skycomposer.semanticgraph.maven.DomainModel.RelationshipCell;
import net.skycomposer.semanticgraph.maven.DomainModel.RuleRow;
import net.skycomposer.semanticgraph.model.ErrorMessage;

/** Reads a {@code model.md} in the format of a domain model, collecting every {@code E-SGR-GEN} problem. */
final class DomainModelReader {
    /** The datatypes a cell may name. */
    static final Set<String> DATATYPES = Set.of("TEXT", "INTEGER", "BIGINT", "DECIMAL", "DOUBLE", "BOOLEAN", "DATE",
            "TIMESTAMP", "UUID", "JSON");
    private static final Pattern ONTOLOGY = Pattern.compile("Ontology: `([^`]+)`(?:, prefix `([^`]*)`)?.*");
    private static final Pattern NAME = Pattern.compile("[A-Z][A-Za-z0-9]*");
    private static final String DEPRECATION = "(?:, deprecated since ([0-9][0-9A-Za-z.]*)(?:, replaced by ([a-z][A-Za-z0-9]*))?)?";
    private static final Pattern FIELD = Pattern.compile("`([a-z][A-Za-z0-9]*)`: ([A-Za-z]+)(, required)?(, aggregate version)?"
            + "(, recording time)?(?:, one of (`[^`]+`(?: \\(deprecated\\))?(?:, `[^`]+`(?: \\(deprecated\\))?)*))?"
            + DEPRECATION);
    private static final Pattern VALUE = Pattern.compile("`([^`]+)`( \\(deprecated\\))?");
    private static final Pattern RELATIONSHIP = Pattern.compile(
            "`([a-z][A-Za-z0-9]*)` (one|optional|many) ([A-Za-z0-9]+)((?:, (?:inverse [a-z][A-Za-z0-9]*|symmetric|transitive))*)"
                    + DEPRECATION);
    private static final Pattern RULE = Pattern.compile("\\* `(dom~[^`]+)` on ([A-Za-z0-9]+): (.+)");

    private final Path file;
    private final List<String> problems;

    private DomainModelReader(final Path file, final List<String> problems) {
        this.file = file;
        this.problems = problems;
    }

    /**
     * @param file     a {@code model.md}
     * @param shown    the name of the file in the generated headers and the errors
     * @param problems where the problems found are added
     * @return its machine-read parts; rows with a problem are left out
     */
    static DomainModel read(final Path file, final Path shown, final List<String> problems) {
        final List<String> lines;
        try {
            lines = Files.readAllLines(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return new DomainModelReader(shown, problems).read(lines);
    }

    private DomainModel read(final List<String> lines) {
        Optional<String> namespace = Optional.empty();
        String prefix = "";
        final List<ConceptRow> concepts = new ArrayList<>();
        final List<RuleRow> rules = new ArrayList<>();
        final List<EventRow> events = new ArrayList<>();
        String section = "";
        for (int i = 0; i < lines.size(); i++) {
            final String line = lines.get(i);
            final int number = i + 1;
            final Matcher ontology = ONTOLOGY.matcher(line);
            if (ontology.matches()) {
                namespace = Optional.of(ontology.group(1));
                prefix = ontology.group(2) == null ? "" : ontology.group(2);
            } else if (line.startsWith("## ")) {
                section = line.substring(3).strip();
            } else if (section.equals("Concepts") && isRow(line) && !line.startsWith("| Concept |")) {
                concept(cells(line), number).ifPresent(concepts::add);
            } else if (section.equals("Events") && isRow(line) && !line.startsWith("| Event |")) {
                event(cells(line), number).ifPresent(events::add);
            } else if (section.equals("Rules") && line.startsWith("* ")) {
                final Matcher rule = RULE.matcher(line.strip());
                if (rule.matches()) {
                    rules.add(new RuleRow(rule.group(1), rule.group(2), rule.group(3).strip(), number));
                } else {
                    problem("E-SGR-GEN-1", number, "the rule '" + line.strip() + "'", "is not written as"
                            + " '* `dom~<rule>~1` on <Concept>: <statement>'.", "Write the rule in that form.");
                }
            }
        }
        return new DomainModel(this.file, namespace, prefix, concepts, rules, events);
    }

    private Optional<ConceptRow> concept(final List<String> cells, final int line) {
        final String row = "the row of " + (cells.isEmpty() ? "?" : cells.getFirst());
        if (cells.size() != 7) {
            problem("E-SGR-GEN-1", line, row, "has " + cells.size() + " cells instead of 7.", "Give the row the columns Concept,"
                    + " Kind, Identity, Attributes, Relationships, Broader, and Definition.");
            return Optional.empty();
        }
        final String name = cells.get(0).replace("`", "");
        if (!NAME.matcher(name).matches()) {
            problem("E-SGR-GEN-1", line, row, "names the concept '" + name + "', which is not in upper camel case.",
                    "Name the concept in upper camel case, such as Customer.");
            return Optional.empty();
        }
        final String kindCell = cells.get(1).toLowerCase(java.util.Locale.ROOT);
        final boolean asynchronous = kindCell.endsWith(", asynchronous writes");
        final String withoutWrites = asynchronous ? kindCell.substring(0, kindCell.lastIndexOf(',')) : kindCell;
        final boolean appendOnly = withoutWrites.endsWith(", append only");
        final String kindName = appendOnly ? withoutWrites.substring(0, withoutWrites.lastIndexOf(',')) : withoutWrites;
        final Kind kind = switch (kindName) {
        case "aggregate" -> Kind.AGGREGATE;
        case "entity" -> Kind.ENTITY;
        case "value object" -> Kind.VALUE_OBJECT;
        case "concept" -> Kind.CONCEPT;
        default -> null;
        };
        if (kind == null || (asynchronous || appendOnly) && kind != Kind.AGGREGATE) {
            problem("E-SGR-GEN-7", line, row, "has the kind '" + cells.get(1) + "', which is unknown.", "Use aggregate,"
                    + " 'aggregate, asynchronous writes', 'aggregate, append only', 'aggregate, append only, asynchronous"
                    + " writes', entity, value object, or concept.");
            return Optional.empty();
        }
        final Optional<Field> identity = none(cells.get(2)) ? Optional.empty() : field(cells.get(2), line, row);
        if (!none(cells.get(2)) && identity.isEmpty()) {
            return Optional.empty();
        }
        final boolean hasIdentity = kind == Kind.AGGREGATE || kind == Kind.ENTITY;
        if (hasIdentity && identity.isEmpty()) {
            problem("E-SGR-GEN-2", line, row, "names no identity for the " + kind.name().toLowerCase(java.util.Locale.ROOT) + " "
                    + name + ".", "Name its identity as `name`: DATATYPE in the Identity column.");
            return Optional.empty();
        }
        if (!hasIdentity && identity.isPresent()) {
            problem("E-SGR-GEN-3", line, row, "names an identity for " + name + ", which is a "
                    + kind.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ') + ".", "Write none in its"
                            + " Identity column; only aggregates and entities have an identity.");
            return Optional.empty();
        }
        final List<Field> attributes = new ArrayList<>();
        for (final String cell : list(cells.get(3), ";")) {
            field(cell, line, row).ifPresent(attributes::add);
        }
        final List<RelationshipCell> relationships = new ArrayList<>();
        for (final String cell : list(cells.get(4), ";")) {
            relationship(cell, line, row).ifPresent(relationships::add);
        }
        return Optional.of(new ConceptRow(name, kind, asynchronous, appendOnly, identity, attributes, relationships,
                list(cells.get(5), ",").stream().map(broader -> broader.replace("`", "")).toList(),
                none(cells.get(6)) ? "" : cells.get(6), line));
    }

    private Optional<EventRow> event(final List<String> cells, final int line) {
        final String row = "the row of " + (cells.isEmpty() ? "?" : cells.getFirst());
        if (cells.size() != 4 || !cells.get(2).matches("[1-9][0-9]*")) {
            problem("E-SGR-GEN-1", line, row, "is not an event row.", "Give the row the columns Event, Aggregate, Version (a"
                    + " number), and Fields.");
            return Optional.empty();
        }
        final List<Field> fields = new ArrayList<>();
        for (final String cell : list(cells.get(3), ";")) {
            field(cell, line, row).ifPresent(fields::add);
        }
        return Optional.of(new EventRow(cells.get(0).replace("`", ""), cells.get(1).replace("`", ""),
                Integer.parseInt(cells.get(2)), fields, line));
    }

    private Optional<Field> field(final String cell, final int line, final String row) {
        final Matcher field = FIELD.matcher(cell.strip());
        if (!field.matches()) {
            problem("E-SGR-GEN-1", line, row, "has the cell '" + cell.strip() + "', which is not `name`: DATATYPE.",
                    "Write it as `name`: DATATYPE, with ', required' when it is required, ', aggregate version' for"
                            + " the version of an aggregate, ', recording time' for the time of an event, ', one of `basic`, `premium`' for its allowed values, and ', deprecated since 2, replaced by other' when it is"
                            + " deprecated.");
            return Optional.empty();
        }
        if (!DATATYPES.contains(field.group(2))) {
            problem("E-SGR-GEN-4", line, row, "gives " + field.group(1) + " the datatype " + field.group(2) + ", which is unknown.",
                    "Use one of " + DATATYPES.stream().sorted().toList() + ".");
            return Optional.empty();
        }
        final List<String> values = new ArrayList<>();
        final List<String> deprecatedValues = new ArrayList<>();
        if (field.group(6) != null) {
            final Matcher value = VALUE.matcher(field.group(6));
            while (value.find()) {
                values.add(value.group(1));
                if (value.group(2) != null) {
                    deprecatedValues.add(value.group(1));
                }
            }
        }
        return Optional.of(new Field(field.group(1), field.group(2), field.group(3) != null, field.group(7),
                field.group(8), field.group(4) != null, field.group(5) != null, values, deprecatedValues));
    }

    private Optional<RelationshipCell> relationship(final String cell, final int line, final String row) {
        final Matcher relationship = RELATIONSHIP.matcher(cell.strip());
        if (!relationship.matches()) {
            problem("E-SGR-GEN-1", line, row, "has the relationship '" + cell.strip() + "', which is not `name` one|optional|many"
                    + " Target.", "Write it as `name` many Target, with ', inverse name', ', symmetric', or"
                            + " ', transitive' when they hold, and ', deprecated since 2, replaced by other' when it is"
                            + " deprecated.");
            return Optional.empty();
        }
        final String modifiers = relationship.group(4);
        final Matcher inverse = Pattern.compile("inverse ([a-z][A-Za-z0-9]*)").matcher(modifiers);
        return Optional.of(new RelationshipCell(relationship.group(1), Multiplicity.valueOf(relationship.group(2)
                .toUpperCase(java.util.Locale.ROOT)), relationship.group(3), inverse.find() ? inverse.group(1) : "",
                modifiers.contains("symmetric"), modifiers.contains("transitive"), relationship.group(5),
                relationship.group(6)));
    }

    private void problem(final String code, final int line, final String row, final String what,
            final String mitigation) {
        this.problems.add(ErrorMessage.of(code, this.file + ":" + line + ": " + row + " " + what,
                mitigation));
    }

    /** Lets {@link ModelGenerator} report a problem of a row in this file's words. */
    static String problem(final String code, final Path file, final int line, final String what,
            final String mitigation) {
        return ErrorMessage.of(code, file + ":" + line + ": " + what, mitigation);
    }

    private static boolean isRow(final String line) {
        return line.startsWith("|") && !line.startsWith("|---") && !line.startsWith("| ---");
    }

    private static List<String> cells(final String line) {
        final String inner = line.strip();
        return Arrays.stream(inner.substring(1, inner.endsWith("|") ? inner.length() - 1 : inner.length())
                .split("\\|", -1)).map(String::strip).toList();
    }

    private static List<String> list(final String cell, final String separator) {
        return none(cell) ? List.of() : Arrays.stream(cell.split(separator)).map(String::strip)
                .filter(entry -> !entry.isEmpty()).toList();
    }

    private static boolean none(final String cell) {
        return cell.isBlank() || cell.equalsIgnoreCase("none");
    }
}
