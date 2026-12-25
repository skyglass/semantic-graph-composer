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
 * parameter (ADR-33), and that the domain models and the compiled semantic model list the same concepts, members, and
 * rules, and every implemented row of a Code Mapping names types and paths that exist
 * ({@code trace-every-concept-from-specification-to-code}).
 */
@Mojo(name = "check", defaultPhase = LifecyclePhase.PROCESS_CLASSES, threadSafe = true)
public class CheckMojo extends AbstractMojo {
    /**
     * The database whose plugin generates the SQL, such as {@code PostgreSQL}; empty to take the only plugin on the
     * plugin's class path (ADR-33).
     */
    @Parameter(property = "semanticGraph.database", defaultValue = "")
    private String database;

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

    /** The project's folder, against which the paths and modules of a Code Mapping are read. */
    @Parameter(defaultValue = "${project.basedir}", readonly = true, required = true)
    private File basedir;

    @Override
    public void execute() throws MojoFailureException {
        final List<String> problems = new ArrayList<>();
        final List<java.nio.file.Path> present = this.models.stream().map(File::toPath).filter(java.nio.file.Files::isRegularFile)
                .toList();
        final List<String> unreadable = new ArrayList<>();
        final List<DomainModel> read = present.stream().map(model -> DomainModelReader.read(model,
                this.basedir.toPath().relativize(model.toAbsolutePath()), unreadable)).toList();
        if (unreadable.isEmpty() && !read.isEmpty()) {
            problems.addAll(SemanticTrace.compare(read, SqlArtifacts.compiledModel(this.classesDirectory.toPath())));
        }
        problems.addAll(unreadable);
        for (final java.nio.file.Path model : present) {
            problems.addAll(SemanticTrace.codeMapping(model, this.basedir.toPath().relativize(model.toAbsolutePath()),
                    this.basedir.toPath()));
        }
        if (this.backlog.isDirectory()) {
            problems.addAll(SpecificationCheck.of(this.backlog.toPath(), this.scenarios.toPath(),
                    this.models.stream().map(File::toPath).toArray(java.nio.file.Path[]::new)).problems());
        } else {
            getLog().info("No backlog at " + this.backlog + ": the specification check is skipped.");
        }
        try {
            problems.addAll(SqlArtifacts.checkNativeQueries(SqlArtifacts.compiledModel(
                    this.classesDirectory.toPath()), this.queries.toPath(), SqlArtifacts.database(this.database)));
        } catch (final net.skycomposer.semanticgraph.model.SemanticGraphException exception) {
            problems.add(exception.getMessage());
        }
        if (!problems.isEmpty()) {
            throw new MojoFailureException(String.join("\n", problems));
        }
        getLog().info("The specification covers its backlog, the native queries are in the words of the model, and the "
                + "domain models and the compiled semantic model agree.");
    }
}
