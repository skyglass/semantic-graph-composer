package net.skycomposer.semanticgraph.processor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The annotated sources of a small shop, built up step by step, in the package {@code com.example.shop}. */
public final class ShopSources {
    /** The package of the sources; the processor derives the prefix {@code shop} from it. */
    public static final String PACKAGE = "com.example.shop";

    private final Map<String, List<String>> annotations = new LinkedHashMap<>();
    private final Map<String, List<String>> members = new LinkedHashMap<>();

    /**
     * @param className  the class's simple name
     * @param annotation an annotation of the class, such as {@code @Aggregate}
     */
    public void annotate(final String className, final String annotation) {
        this.annotations.computeIfAbsent(className, name -> new ArrayList<>()).add(annotation);
        this.members.computeIfAbsent(className, name -> new ArrayList<>());
    }

    /** @param className a class without annotations */
    public void plain(final String className) {
        this.annotations.computeIfAbsent(className, name -> new ArrayList<>());
        this.members.computeIfAbsent(className, name -> new ArrayList<>());
    }

    /**
     * @param className the class's simple name
     * @param member    a field with its annotations
     */
    public void member(final String className, final String member) {
        this.members.computeIfAbsent(className, name -> new ArrayList<>()).add(member);
    }

    /**
     * @param datatype a datatype's name
     * @return the Java type whose datatype the processor infers as it
     */
    public static String javaType(final String datatype) {
        return switch (datatype) {
        case "TEXT" -> "String";
        case "INTEGER" -> "int";
        case "BIGINT" -> "long";
        case "DECIMAL" -> "java.math.BigDecimal";
        case "BOOLEAN" -> "boolean";
        case "TIMESTAMP" -> "java.time.Instant";
        case "UUID" -> "java.util.UUID";
        default -> throw new IllegalArgumentException("No Java type for " + datatype);
        };
    }

    /** @return the sources by qualified class name */
    public Map<String, String> sources() {
        final Map<String, String> sources = new LinkedHashMap<>();
        this.annotations.forEach((className, classAnnotations) -> sources.put(PACKAGE + "." + className,
                "package " + PACKAGE + ";\n\nimport java.util.List;\nimport net.skycomposer.semanticgraph.annotation.*;\n\n"
                        + String.join("\n", classAnnotations) + (classAnnotations.isEmpty() ? "" : "\n")
                        + "public class " + className + " {\n"
                        + String.join("", this.members.get(className).stream().map(m -> "    " + m + "\n").toList())
                        + "}\n"));
        return sources;
    }
}
