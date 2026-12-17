package net.skycomposer.semanticgraph.maven;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

/** Generates the annotated base classes of the project from its domain models, before compiling (ADR-20). */
@Mojo(name = "generate", defaultPhase = LifecyclePhase.GENERATE_SOURCES, threadSafe = true)
public class GenerateMojo extends AbstractMojo {
    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    /** The {@code model.md} files to generate from. */
    @Parameter(defaultValue = "${project.basedir}/doc/model.md", required = true)
    private List<File> models;

    /** The Java package of the generated classes. */
    @Parameter(required = true)
    private String packageName;

    /** Where the generated sources are written; it is added to the compiled sources. */
    @Parameter(defaultValue = "${project.build.directory}/generated-sources/semantic-graph", required = true)
    private File outputDirectory;

    // [impl -> dsn~generated-model-with-generation-gap~1]
    @Override
    public void execute() throws MojoFailureException {
        final ModelGenerator.Generated generated = ModelGenerator.generate(this.project.getBasedir().toPath(),
                this.models.stream().map(File::toPath).toList(), this.packageName);
        if (!generated.problems().isEmpty()) {
            throw new MojoFailureException(String.join("\n", generated.problems()));
        }
        final Path output = this.outputDirectory.toPath();
        try {
            for (final Map.Entry<String, String> source : generated.sources().entrySet()) {
                final Path file = output.resolve(source.getKey());
                Files.createDirectories(file.getParent());
                if (!Files.exists(file) || !Files.readString(file).equals(source.getValue())) {
                    Files.writeString(file, source.getValue());
                }
            }
        } catch (final IOException exception) {
            throw new MojoFailureException("The generated sources cannot be written to " + output + ".", exception);
        }
        this.project.addCompileSourceRoot(output.toString());
        getLog().info("Generated " + generated.sources().size() + " sources from " + this.models.size()
                + " domain models into " + output + ".");
    }
}
