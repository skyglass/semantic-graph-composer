package net.skycomposer.semanticgraph.maven;

import java.io.File;
import java.util.Optional;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Writes the Flyway migration of the relational schema from the compiled semantic model into the compiled classes,
 * at {@code db/migration/semanticgraph}, a location of the library's own with a history table of its own (ADR-23):
 * the application's Spring Boot runs it through its data source, so through the gateway.
 */
@Mojo(name = "migration", defaultPhase = LifecyclePhase.PROCESS_CLASSES, threadSafe = true)
public class MigrationMojo extends AbstractMojo {
    /** The compiled classes, which hold the semantic model and receive the migration. */
    @Parameter(defaultValue = "${project.build.outputDirectory}", required = true)
    private File classesDirectory;

    @Override
    public void execute() {
        final Optional<java.nio.file.Path> written = SqlArtifacts.writeMigration(this.classesDirectory.toPath(),
                SqlArtifacts.compiledModel(this.classesDirectory.toPath()));
        written.ifPresentOrElse(migration -> getLog().info("Wrote the migration " + migration + "."),
                () -> getLog().info("The semantic model stores no concept: no migration to write."));
    }
}
