package net.skycomposer.semanticgraph.sql.postgresql;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** The SQL modules generate every statement themselves: no ORM is on their side of the class path (ADR-33). */
class SqlModulesArchitectureTest {
    private static final JavaClasses SQL_MODULES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("net.skycomposer.semanticgraph.sql.spi", "net.skycomposer.semanticgraph.sql.postgresql");

    // [utest -> dsn~sql-generated-by-a-module-per-database~1]
    @Test
    void noSqlModuleUsesAnOrm() {
        noClasses().that().resideInAnyPackage("net.skycomposer.semanticgraph.sql..").should().dependOnClassesThat()
                .resideInAnyPackage("org.hibernate..", "jakarta.persistence..", "javax.persistence..",
                        "org.eclipse.persistence..", "org.jooq..", "org.mybatis..", "org.apache.ibatis..")
                .because("the library generates the SQL itself (ADR-33)").check(SQL_MODULES);
    }

    @Test
    void theSpiDependsOnNoDatabaseModule() {
        noClasses().that().resideInAPackage("net.skycomposer.semanticgraph.sql.spi..").should().dependOnClassesThat()
                .resideInAPackage("net.skycomposer.semanticgraph.sql.postgresql..")
                .because("a database module implements the SPI, never the other way round").check(SQL_MODULES);
    }
}
