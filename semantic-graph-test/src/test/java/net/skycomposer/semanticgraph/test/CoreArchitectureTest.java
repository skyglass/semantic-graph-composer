package net.skycomposer.semanticgraph.test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;

import net.skycomposer.semanticgraph.model.violation.HibernateInTheModel;
import net.skycomposer.semanticgraph.translator.violation.SpringInTheTranslator;

/** The core modules import no ORM and no framework (ADR-17), so an ORM or Spring stays an optional adapter. */
class CoreArchitectureTest {
    static final ArchRule CORE_FREE_OF_ORM_AND_FRAMEWORK = noClasses().that().resideInAnyPackage(
            "net.skycomposer.semanticgraph.annotation..", "net.skycomposer.semanticgraph.model..",
            "net.skycomposer.semanticgraph.processor..", "net.skycomposer.semanticgraph.translator..")
            .should().dependOnClassesThat().resideInAnyPackage("org.hibernate..", "org.springframework..",
                    "jakarta.persistence..")
            .because("the core is ORM-neutral; Hibernate and Spring are optional adapters (ADR-17)");

    // [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Test
    void theCoreModulesImportNoOrmAndNoFramework() {
        final JavaClasses core = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("net.skycomposer.semanticgraph.annotation", "net.skycomposer.semanticgraph.model",
                        "net.skycomposer.semanticgraph.processor", "net.skycomposer.semanticgraph.translator");
        assertThat(core).as("the classes of the core modules").hasSizeGreaterThan(20);
        CORE_FREE_OF_ORM_AND_FRAMEWORK.check(core);
    }

    // [utest -> dsn~tests-of-a-library-on-a-deployed-gateway~1]
    @Test
    void failsACoreClassThatDependsOnHibernateOrSpring() {
        final JavaClasses broken = new ClassFileImporter().importClasses(HibernateInTheModel.class,
                SpringInTheTranslator.class);
        assertThat(CORE_FREE_OF_ORM_AND_FRAMEWORK.evaluate(broken).getFailureReport().getDetails())
                .hasSize(2).anyMatch(detail -> detail.contains("org.hibernate"))
                .anyMatch(detail -> detail.contains("org.springframework"));
    }
}
