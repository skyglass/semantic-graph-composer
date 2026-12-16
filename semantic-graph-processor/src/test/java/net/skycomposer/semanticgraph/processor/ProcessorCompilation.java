package net.skycomposer.semanticgraph.processor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

import net.skycomposer.semanticgraph.model.SemanticModel;

/** Compiles Java sources in memory with the semantic model processor, the way a client application's build runs it. */
public final class ProcessorCompilation {
    /**
     * @param succeeded whether the build succeeded
     * @param errors    the messages of its errors
     * @param model     the JSON semantic model it wrote
     * @param ontology  the Turtle ontology it wrote
     */
    public record Result(boolean succeeded, List<String> errors, Optional<String> model, Optional<String> ontology) {
    }

    private ProcessorCompilation() {
    }

    /**
     * @param sources the sources by qualified class name ({@code com.example.shop.package-info} for a package)
     * @return the result of the build
     */
    public static Result compile(final Map<String, String> sources) {
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try {
            final Path output = Files.createTempDirectory("semantic-graph-processor");
            try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, Locale.ROOT,
                    StandardCharsets.UTF_8)) {
                files.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(output));
                final List<JavaFileObject> units = new ArrayList<>();
                sources.forEach((name, source) -> units.add(new Source(name, source)));
                final JavaCompiler.CompilationTask task = compiler.getTask(null, files, diagnostics,
                        List.of("-proc:only", "-classpath", System.getProperty("java.class.path")), null, units);
                task.setProcessors(List.of(new SemanticModelProcessor()));
                final boolean succeeded = task.call();
                final List<String> errors = diagnostics.getDiagnostics().stream()
                        .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                        .map(diagnostic -> diagnostic.getMessage(Locale.ROOT)).toList();
                return new Result(succeeded, errors, read(output.resolve(SemanticModel.RESOURCE)),
                        read(output.resolve(SemanticModel.ONTOLOGY_RESOURCE)));
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Optional<String> read(final Path path) throws IOException {
        return Files.exists(path) ? Optional.of(Files.readString(path)) : Optional.empty();
    }

    private static final class Source extends SimpleJavaFileObject {
        private final String code;

        Source(final String name, final String code) {
            super(URI.create("string:///" + name.replace('.', '/') + Kind.SOURCE.extension), Kind.SOURCE);
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(final boolean ignoreEncodingErrors) {
            return this.code;
        }
    }
}
