package net.skycomposer.semanticgraph.maven;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * Releases the compiled semantic model (ADR-23): compares it with the model of the last earlier release, kept in the
 * sources at {@code META-INF/semantic-graph/releases}, and writes only the difference as the next Flyway migration at
 * {@code db/migration/semanticgraph}, a location of the library's own with a history table of its own. The developer
 * commits both; the application's Spring Boot runs the migrations through its data source, so through the gateway.
 */
@Mojo(name = "migration", defaultPhase = LifecyclePhase.PROCESS_CLASSES, threadSafe = true)
public class MigrationMojo extends AbstractMojo {
    /** The compiled classes, which hold the semantic model and receive the released files. */
    @Parameter(defaultValue = "${project.build.outputDirectory}", required = true)
    private File classesDirectory;

    /** The resources of the sources, which keep the released models and migrations. */
    @Parameter(defaultValue = "${project.basedir}/src/main/resources", required = true)
    private File resourcesDirectory;

    /**
     * The database whose plugin generates the SQL, such as {@code PostgreSQL}; empty to take the only plugin on the
     * plugin's class path (ADR-33).
     */
    @Parameter(property = "semanticGraph.database", defaultValue = "")
    private String database;

    /**
     * The application's release: the files of this release are written again while it is the same, the files of every
     * earlier release never.
     */
    @Parameter(property = "semanticGraph.release", defaultValue = "${project.version}", required = true)
    private String release;

    @Override
    public void execute() throws MojoFailureException {
        final ModelReleases releases;
        try {
            releases = new ModelReleases(this.resourcesDirectory.toPath(), this.classesDirectory.toPath(),
                    this.release, SqlArtifacts.database(this.database));
        } catch (final net.skycomposer.semanticgraph.model.SemanticGraphException exception) {
            throw new MojoFailureException(exception.getMessage(), exception);
        }
        try {
            final SemanticModel compiled = SqlArtifacts.compiledModel(this.classesDirectory.toPath());
            final Map<String, List<String>> uses = DeprecatedUses.scan(compiled, this.classesDirectory.toPath(),
                    this.classesDirectory.toPath().resolve(SqlArtifacts.QUERIES));
            uses.forEach((member, found) -> getLog().info("This release still uses the deprecated " + member + ": "
                    + String.join(", ", found) + "."));
            final ModelReleases.Outcome outcome = releases.release(compiled, uses);
            outcome.model().ifPresentOrElse(model -> getLog().info("Released the semantic model version "
                    + outcome.version().orElseThrow() + " (" + outcome.kind().name().toLowerCase(java.util.Locale.ROOT)
                    + ") in " + model + "."), () -> getLog().info("The semantic model is the one already released: "
                            + "no migration to write."));
            outcome.migration().ifPresent(migration -> getLog().info("Wrote the migration " + migration + "."));
            releases.recordTheDatabase();
        } catch (final ModelReleaseException exception) {
            exception.problems().forEach(getLog()::error);
            throw new MojoFailureException("The semantic model cannot be released: " + exception.problems().size()
                    + " problem(s) above.");
        }
    }
}
