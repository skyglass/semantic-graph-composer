package net.skycomposer.semanticgraph.coveragemap;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import javax.management.JMException;
import javax.management.MBeanServer;
import javax.management.ObjectName;

import org.jacoco.core.data.ExecutionDataReader;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

/**
 * Writes, for every test class a full run ran, the library classes it ran and its time, one file per test class in the
 * directory of the system property {@code semanticgraph.coverage-map}: {@code <test class>\t<seconds>\t<classes>}.
 * It reads the coverage from the JaCoCo agent over JMX and resets it after each test class, so each class gets the
 * coverage of its own run; without the property or the agent it does nothing (ADR-49).
 */
public final class CoverageMapListener implements TestExecutionListener {
    /** The system property naming the directory of the map. */
    public static final String DIRECTORY = "semanticgraph.coverage-map";
    private static final String LIBRARY = "net/skycomposer/semanticgraph/";
    private final Map<String, Long> started = new ConcurrentHashMap<>();

    @Override
    public void testPlanExecutionStarted(final TestPlan testPlan) {
        // The start of the JVM belongs to no test class.
        runtime().ifPresent(CoverageMapListener::executionData);
    }

    @Override
    public void executionStarted(final TestIdentifier test) {
        testClass(test).ifPresent(name -> this.started.put(test.getUniqueId(), System.nanoTime()));
    }

    @Override
    // [impl -> dsn~select-the-tests-through-the-gateway-by-recorded-coverage~1]
    public void executionFinished(final TestIdentifier test, final TestExecutionResult result) {
        final Optional<String> name = testClass(test);
        final Long start = this.started.remove(test.getUniqueId());
        final Optional<ObjectName> runtime = runtime();
        if (name.isEmpty() || start == null || runtime.isEmpty()) {
            return;
        }
        final double seconds = (System.nanoTime() - start) / 1e9;
        write(Path.of(System.getProperty(DIRECTORY)), name.get(), seconds, classesRun(executionData(runtime.get())));
    }

    /**
     * @param directory the directory of the map
     * @param testClass the test class
     * @param seconds   how long it ran
     * @param classes   the library classes it ran
     */
    static void write(final Path directory, final String testClass, final double seconds, final Set<String> classes) {
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(testClass + ".tsv"), testClass + "\t"
                    + String.format(Locale.ROOT, "%.1f", seconds) + "\t" + String.join(",", classes) + "\n");
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param executionData the execution data of the JaCoCo agent
     * @return the library classes that ran, by their binary names
     */
    static Set<String> classesRun(final byte[] executionData) {
        final Set<String> classes = new TreeSet<>();
        final ExecutionDataReader reader = new ExecutionDataReader(new ByteArrayInputStream(executionData));
        reader.setSessionInfoVisitor(session -> { });
        reader.setExecutionDataVisitor(data -> {
            if (data.hasHits() && data.getName().startsWith(LIBRARY)) {
                classes.add(data.getName().replace('/', '.'));
            }
        });
        try {
            reader.read();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return classes;
    }

    private static Optional<String> testClass(final TestIdentifier test) {
        return test.getSource().filter(ClassSource.class::isInstance).map(ClassSource.class::cast)
                .filter(source -> !source.getClassName().contains("$")).map(ClassSource::getClassName)
                .filter(name -> test.isContainer());
    }

    private static Optional<ObjectName> runtime() {
        if (System.getProperty(DIRECTORY) == null) {
            return Optional.empty();
        }
        try {
            final ObjectName name = new ObjectName("org.jacoco:type=Runtime");
            return ManagementFactory.getPlatformMBeanServer().isRegistered(name) ? Optional.of(name)
                    : Optional.empty();
        } catch (final JMException exception) {
            return Optional.empty();
        }
    }

    private static byte[] executionData(final ObjectName runtime) {
        final MBeanServer server = ManagementFactory.getPlatformMBeanServer();
        try {
            return (byte[]) server.invoke(runtime, "getExecutionData", new Object[] {true},
                    new String[] {"boolean"});
        } catch (final JMException exception) {
            throw new IllegalStateException("The JaCoCo agent gave no coverage.", exception);
        }
    }
}
