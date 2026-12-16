package net.skycomposer.semanticgraph.test.gateway;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Runs a test class against a real SQL Gateway Composer in front of PostgreSQL with Apache AGE (ADR-32). The gateway is
 * started from the jar named by the system property or JUnit configuration parameter {@code sgc.gateway.jar} on first
 * use, shared by every test class of the JVM, and stopped after the last one. Each test class gets a schema and role of
 * its own: declare a {@link GatewayEnvironment.TestSchema} parameter in a constructor, a {@code @BeforeAll} method, or a
 * test method.
 *
 * <pre>{@code
 * @SemanticGraphTest(schema = "shop")
 * class ShopIT {
 *     @Test
 *     void storesACustomer(TestSchema shop) {
 *         DataSource dataSource = shop.dataSource();
 *         // ...
 *     }
 * }
 * }</pre>
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ExtendWith(SemanticGraphExtension.class)
public @interface SemanticGraphTest {
    /** @return the prefix of the test class's schema and role, lower case, such as {@code shop} */
    String schema() default "test";
}
