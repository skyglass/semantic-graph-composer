package net.skycomposer.semanticgraph.maven;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import net.skycomposer.semanticgraph.test.specification.SpecificationCheck;

/**
 * Checks, after compiling, that the project's scenarios cover every acceptance criterion and competency question of its
 * backlog in the words of its domain model ({@code derive-scenarios-from-backlog-acceptance-criteria}), and that every
 * native analytical query names only tables and columns of the compiled semantic model, with every value a bound
 * parameter (ADR-33).
 */
@Mojo(name = "check", defaultPhase = LifecyclePhase.PROCESS_CLASSES, threadSafe = true)
public class CheckMojo extends AbstractMojo {
    /** The folder of the backlog issues. */
    @Parameter(defaultValue = "${project.basedir}/doc/backlog", required = true)
    private File backlog;

    /** The folder below which the feature files are. */
    @Parameter(defaultValue = "${project.basedir}/doc/specification", required = true)
    private File scenarios;

    /** The {@code model.md} files. */
    @Parameter(defaultValue = "${project.basedir}/doc/model.md", required = true)
    private List<File> models;

    /** The native analytical queries, one {@code <name>.sql} each. */
    @Parameter(defaultValue = "${project.basedir}/src/main/resources/" + SqlArtifacts.QUERIES, required = true)
    private File queries;

    /** The compiled classes, which hold the semantic model. */
    @Parameter(defaultValue = "${project.build.outputDirectory}", required = true)
    private File classesDirectory;

    @Override
    public void execute() throws MojoFailureException {
        final List<String> problems = new ArrayList<>();
        if (this.backlog.isDirectory()) {
            problems.addAll(SpecificationCheck.of(this.backlog.toPath(), this.scenarios.toPath(),
                    this.models.stream().map(File::toPath).toArray(java.nio.file.Path[]::new)).problems());
        } else {
            getLog().info("No backlog at " + this.backlog + ": the specification check is skipped.");
        }
        problems.addAll(SqlArtifacts.checkNativeQueries(SqlArtifacts.compiledModel(this.classesDirectory.toPath()),
                this.queries.toPath()));
        if (!problems.isEmpty()) {
            throw new MojoFailureException(String.join("\n", problems));
        }
        getLog().info("The specification covers its backlog, and the native queries are in the words of the model.");
    }
}
