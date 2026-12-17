package net.skycomposer.semanticgraph.maven;

import java.io.File;
import java.util.List;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import net.skycomposer.semanticgraph.test.specification.SpecificationCheck;

/**
 * Checks that the project's scenarios cover every acceptance criterion and competency question of its backlog, in the
 * words of its domain model ({@code derive-scenarios-from-backlog-acceptance-criteria}).
 */
@Mojo(name = "check", defaultPhase = LifecyclePhase.VALIDATE, threadSafe = true)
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

    @Override
    public void execute() throws MojoFailureException {
        final List<String> problems = SpecificationCheck.of(this.backlog.toPath(), this.scenarios.toPath(),
                this.models.stream().map(File::toPath).toArray(java.nio.file.Path[]::new)).problems();
        if (!problems.isEmpty()) {
            throw new MojoFailureException(String.join("\n", problems));
        }
        getLog().info("The specification covers its backlog in the words of its model.");
    }
}
