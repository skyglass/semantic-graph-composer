package net.skycomposer.semanticgraph.maven;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Names;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * The uses of the semantic model's deprecated members in an application's own code (ADR-23): in its compiled classes,
 * a read or write of the member's field or a call of its getter or setter on the concept's class or a subclass,
 * outside the class that declares it; in its native queries, the member's column or link table. SQL built at run time
 * is not seen.
 */
public final class DeprecatedUses {
    private DeprecatedUses() {
    }

    /** A deprecated member of a concept, as the code and the SQL name it. */
    private record Member(String key, String declaringClass, String field, Set<String> accessors, String column) {
    }

    /**
     * @param model   the compiled semantic model
     * @param classes the compiled classes of the application
     * @param queries the folder of its native queries; a missing folder has none
     * @return every use by member ({@code Concept.member}), each as {@code Class.method:line} or {@code query name:line},
     *         sorted; members without uses are left out
     */
    // [impl -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
    public static Map<String, List<String>> scan(final SemanticModel model, final Path classes, final Path queries) {
        final List<Member> members = members(model);
        final Map<String, Set<String>> uses = new TreeMap<>();
        if (members.isEmpty()) {
            return Map.of();
        }
        final Map<String, ClassReader> readers = readers(classes);
        final Map<String, String> superclasses = new HashMap<>();
        readers.forEach((name, reader) -> superclasses.put(name, reader.getSuperName()));
        readers.forEach((name, reader) -> reader.accept(new UsesVisitor(name, members, superclasses, uses),
                ClassReader.SKIP_FRAMES));
        scanQueries(members, queries, uses);
        final Map<String, List<String>> sorted = new TreeMap<>();
        uses.forEach((member, found) -> sorted.put(member, List.copyOf(found)));
        return sorted;
    }

    private static List<Member> members(final SemanticModel model) {
        final List<Member> members = new ArrayList<>();
        for (final Concept concept : model.concepts()) {
            final String declaring = concept.javaType() == null ? "" : concept.javaType().replace('.', '/');
            concept.attributes().stream().filter(attribute -> attribute.deprecated()).forEach(attribute -> members.add(
                    member(concept, declaring, attribute.name(), concept.stored() ? Names.column(attribute) : "")));
            for (final Relationship relation : concept.relations()) {
                if (relation.deprecated()) {
                    members.add(member(concept, declaring, relation.name(), concept.stored()
                            ? column(model, concept, relation) : ""));
                }
            }
        }
        return members;
    }

    private static String column(final SemanticModel model, final Concept concept, final Relationship relation) {
        final ConceptKind target = model.concept(relation.target()).map(Concept::kind).orElse(ConceptKind.AGGREGATE);
        if (target == ConceptKind.VALUE_OBJECT) {
            return Names.valueColumn(relation);
        }
        return relation.cardinality() == Cardinality.MANY ? Names.linkTable(concept, relation)
                : Names.referenceColumn(relation);
    }

    private static Member member(final Concept concept, final String declaring, final String name,
            final String column) {
        final String capitalized = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
        return new Member(concept.name() + "." + name, declaring, name,
                Set.of("get" + capitalized, "set" + capitalized, "is" + capitalized), column);
    }

    private static Map<String, ClassReader> readers(final Path classes) {
        final Map<String, ClassReader> readers = new TreeMap<>();
        if (!Files.isDirectory(classes)) {
            return readers;
        }
        try (Stream<Path> files = Files.walk(classes)) {
            for (final Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                try (InputStream input = Files.newInputStream(file)) {
                    final ClassReader reader = new ClassReader(input);
                    readers.put(reader.getClassName(), reader);
                }
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return readers;
    }

    private static void scanQueries(final List<Member> members, final Path queries,
            final Map<String, Set<String>> uses) {
        if (!Files.isDirectory(queries)) {
            return;
        }
        try (Stream<Path> files = Files.list(queries)) {
            for (final Path query : files.filter(file -> file.toString().endsWith(".sql")).sorted().toList()) {
                final String name = query.getFileName().toString().replaceFirst("\\.sql$", "");
                final List<String> lines = Files.readAllLines(query);
                for (final Member member : members) {
                    if (member.column().isEmpty()) {
                        continue;
                    }
                    final Pattern column = Pattern.compile("(?i)(?<![A-Za-z0-9_])\"?" + Pattern.quote(member.column())
                            + "\"?(?![A-Za-z0-9_])");
                    for (int line = 0; line < lines.size(); line++) {
                        if (column.matcher(lines.get(line)).find()) {
                            uses.computeIfAbsent(member.key(), key -> new TreeSet<>()).add("query " + name + ":"
                                    + (line + 1));
                        }
                    }
                }
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Finds the uses in the methods of one class. */
    private static final class UsesVisitor extends ClassVisitor {
        private final String className;
        private final List<Member> members;
        private final Map<String, String> superclasses;
        private final Map<String, Set<String>> uses;

        UsesVisitor(final String className, final List<Member> members, final Map<String, String> superclasses,
                final Map<String, Set<String>> uses) {
            super(Opcodes.ASM9);
            this.className = className;
            this.members = members;
            this.superclasses = superclasses;
            this.uses = uses;
        }

        @Override
        public MethodVisitor visitMethod(final int access, final String method, final String descriptor,
                final String signature, final String[] exceptions) {
            return new MethodVisitor(Opcodes.ASM9) {
                private int line;

                @Override
                public void visitLineNumber(final int number, final Label start) {
                    this.line = number;
                }

                @Override
                public void visitFieldInsn(final int opcode, final String owner, final String name,
                        final String fieldDescriptor) {
                    record(owner, member -> member.field().equals(name));
                }

                @Override
                public void visitMethodInsn(final int opcode, final String owner, final String name,
                        final String methodDescriptor, final boolean isInterface) {
                    record(owner, member -> member.accessors().contains(name));
                }

                @Override
                public void visitInvokeDynamicInsn(final String name, final String dynamicDescriptor,
                        final Handle bootstrap, final Object... arguments) {
                    // A method reference, such as account::getOwnerName, is a handle among the bootstrap arguments.
                    for (final Object argument : arguments) {
                        if (argument instanceof final Handle handle) {
                            record(handle.getOwner(), member -> member.accessors().contains(handle.getName())
                                    || member.field().equals(handle.getName()));
                        }
                    }
                }

                private void record(final String owner, final java.util.function.Predicate<Member> named) {
                    for (final Member member : UsesVisitor.this.members) {
                        if (named.test(member) && !UsesVisitor.this.className.equals(member.declaringClass())
                                && isA(owner, member.declaringClass())) {
                            UsesVisitor.this.uses.computeIfAbsent(member.key(), key -> new TreeSet<>()).add(
                                    UsesVisitor.this.className.replace('/', '.') + "." + method + ":" + this.line);
                        }
                    }
                }
            };
        }

        private boolean isA(final String type, final String declaring) {
            String current = type;
            while (current != null) {
                if (current.equals(declaring)) {
                    return true;
                }
                current = this.superclasses.get(current);
            }
            return false;
        }
    }
}
