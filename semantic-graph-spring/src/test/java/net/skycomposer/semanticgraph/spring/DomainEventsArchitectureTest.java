package net.skycomposer.semanticgraph.spring;

import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import net.skycomposer.semanticgraph.sql.spi.AggregateStatements;

/** No event without its change: only a save or a delete of an aggregate writes its events (ADR-38, G9). */
class DomainEventsArchitectureTest {
    private static final JavaClasses LIBRARY = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("net.skycomposer.semanticgraph");

    // [utest -> dsn~events-recorded-with-their-change~1]
    @Test
    void onlyTheRepositoryWritesAnEventRow() {
        noClasses().that().doNotHaveFullyQualifiedName(SemanticGraphRepository.class.getName()).should()
                .callMethod(AggregateStatements.class, "recordEvent")
                .because("an event is written only with its change (ADR-38)").check(LIBRARY);
    }

    // [utest -> dsn~events-recorded-with-their-change~1]
    @Test
    void onlyASaveOrADeleteWritesTheEventsOfItsChange() {
        methods().that().areDeclaredIn(SemanticGraphRepository.class).and().haveName("recordEvents").should()
                .bePrivate().andShould().onlyBeCalled().byMethodsThat(nameMatching(
                        "save|delete|lambda\\$(save|delete)\\$\\d+"))
                .because("no method of the library writes an event outside a change (ADR-38)").check(LIBRARY);
    }
}
