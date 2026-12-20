package net.skycomposer.semanticgraph.test.gateway;

import java.util.regex.Pattern;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.junit.platform.commons.support.AnnotationSupport;

import net.skycomposer.semanticgraph.test.gateway.GatewayEnvironment.TestSchema;

/**
 * The extension of {@link SemanticGraphTest}: leases the shared gateway environment for the test run, which ends the
 * lease when the run ends, and creates the test class's schema and role before its {@code @BeforeAll} methods.
 */
public final class SemanticGraphExtension implements BeforeAllCallback, ParameterResolver,
        TestExecutionExceptionHandler {
    /** The system property or JUnit configuration parameter that names the gateway's jar. */
    public static final String GATEWAY_JAR = "sgc.gateway.jar";

    private static final Namespace NAMESPACE = Namespace.create(SemanticGraphExtension.class);
    private static final Pattern PREFIX = Pattern.compile("[a-z][a-z0-9_]{0,30}");

    /** A lease of the shared environment, ended by JUnit when the test run ends. */
    private record Lease(GatewayEnvironment environment) implements AutoCloseable {
        @Override
        public void close() {
            GatewayEnvironment.release();
        }
    }

    @Override
    // [impl -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    public void beforeAll(final ExtensionContext context) {
        final String prefix = AnnotationSupport.findAnnotation(context.getRequiredTestClass(), SemanticGraphTest.class)
                .map(SemanticGraphTest::schema).orElse("test");
        if (!PREFIX.matcher(prefix).matches()) {
            throw new IllegalArgumentException("The schema prefix '" + prefix + "' of @SemanticGraphTest on "
                    + context.getRequiredTestClass().getName() + " is no lower-case name of up to 31 characters.");
        }
        final Lease lease = context.getRoot().getStore(NAMESPACE).computeIfAbsent(Lease.class,
                key -> new Lease(GatewayEnvironment.acquire(GatewayEnvironment.gatewayJar(context
                        .getConfigurationParameter(GATEWAY_JAR).orElse(null)), context.getRequiredTestClass()
                        .getSimpleName())), Lease.class);
        context.getStore(NAMESPACE).computeIfAbsent(TestSchema.class, key -> lease.environment().isolated(prefix),
                TestSchema.class);
    }

    /** Names the log of the gateway the failing test used, so its cause is one file away. */
    @Override
    // [impl -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    public void handleTestExecutionException(final ExtensionContext context, final Throwable failure)
            throws Throwable {
        final Lease lease = context.getRoot().getStore(NAMESPACE).get(Lease.class, Lease.class);
        if (lease != null) {
            failure.addSuppressed(new GatewayLog(lease.environment().log()));
        }
        throw failure;
    }

    /** The log of the gateway a failing test used, added to its failure. */
    static final class GatewayLog extends Exception {
        private static final long serialVersionUID = 1L;

        GatewayLog(final java.nio.file.Path log) {
            super("The log of the gateway this test used: " + log, null, false, false);
        }
    }

    @Override
    public boolean supportsParameter(final ParameterContext parameter, final ExtensionContext context) {
        return parameter.getParameter().getType() == TestSchema.class;
    }

    @Override
    public Object resolveParameter(final ParameterContext parameter, final ExtensionContext context) {
        ExtensionContext classContext = context;
        while (classContext.getTestMethod().isPresent() && classContext.getParent().isPresent()) {
            classContext = classContext.getParent().get();
        }
        return classContext.getStore(NAMESPACE).get(TestSchema.class, TestSchema.class);
    }
}
