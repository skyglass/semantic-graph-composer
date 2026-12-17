package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;

// [utest -> dsn~migrations-from-the-difference-of-two-semantic-models~1]
class DeprecatedUsesTest {
    private static final Concept ACCOUNT = new Concept("Account", "com.example.AccountBase", ConceptKind.AGGREGATE, "",
            "", List.of(), new Attribute("accountNumber", Datatype.TEXT, true), List.of(new Attribute("ownerName",
                    Datatype.TEXT, false, "2", "beneficialOwner"), new Attribute("balance", Datatype.DECIMAL, false)),
            List.of(new Relationship("paidTo", "Account", Cardinality.MANY, "", false, false, "2", ""),
                    new Relationship("branch", "Account", Cardinality.OPTIONAL, "", false, false, "2", "")),
            List.of(), false);
    private static final SemanticModel MODEL = new SemanticModel("urn:x#", "x", List.of(ACCOUNT), List.of());

    @TempDir
    private Path project;

    @Test
    void findsFieldsAndAccessorsOfDeprecatedMembersOnTheConceptAndItsSubclassesOutsideTheDeclaringClass()
            throws IOException {
        compile(Map.of("AccountBase", """
                package com.example;

                public abstract class AccountBase {
                    @Deprecated(forRemoval = true) protected String ownerName;
                    protected java.math.BigDecimal balance;
                    @SuppressWarnings("removal")
                    public String getOwnerName() { return ownerName; }
                }
                """, "Account", """
                package com.example;

                public class Account extends AccountBase {
                    @SuppressWarnings("removal")
                    String shout() {
                        return ownerName.toUpperCase();
                    }
                }
                """, "Report", """
                package com.example;

                public class Report {
                    @SuppressWarnings("removal")
                    String owner(final Account account) {
                        final java.util.function.Supplier<String> name = account::getOwnerName;
                        return name.get();
                    }

                    java.math.BigDecimal balance(final Account account) {
                        return account.balance;
                    }

                    String unrelated(final Other other) {
                        return other.ownerName;
                    }
                }
                """, "Other", """
                package com.example;

                public class Other {
                    public String ownerName;
                }
                """));

        assertThat(DeprecatedUses.scan(MODEL, classes(), this.project.resolve("none"))).containsExactly(
                Map.entry("Account.ownerName", List.of("com.example.Account.shout:6", "com.example.Report.owner:6")));
    }

    @Test
    void findsTheColumnsAndLinkTablesOfDeprecatedMembersInNativeQueries() throws IOException {
        final Path queries = Files.createDirectories(this.project.resolve("queries"));
        Files.writeString(queries.resolve("owners.sql"), "SELECT account_number,\n       \"owner_name\"\nFROM account\n");
        Files.writeString(queries.resolve("payments.sql"), "SELECT * FROM account_paid_to\nJOIN account ON branch_id = 1\n");
        Files.writeString(queries.resolve("unrelated.sql"), "SELECT previous_owner_name FROM account\n");
        Files.writeString(queries.resolve("notes.txt"), "owner_name");

        assertThat(DeprecatedUses.scan(MODEL, classes(), queries)).containsExactly(
                Map.entry("Account.branch", List.of("query payments:2")),
                Map.entry("Account.ownerName", List.of("query owners:2")),
                Map.entry("Account.paidTo", List.of("query payments:1")));
    }

    @Test
    void findsNothingWithoutDeprecatedMembers() {
        assertThat(DeprecatedUses.scan(SemanticModel.empty(), classes(), this.project)).isEmpty();
    }

    @Test
    void ordersReleasesByTheirNumbers() {
        assertThat(ModelReleases.compareReleases("1.10.0", "1.9.2")).isPositive();
        assertThat(ModelReleases.compareReleases("2", "10")).isNegative();
        assertThat(ModelReleases.compareReleases("1.0", "1.0.1")).isNegative();
        assertThat(ModelReleases.compareReleases("1.0-rc", "1.0-beta")).isPositive();
        assertThat(ModelReleases.compareReleases("3", "3")).isZero();
    }

    private Path classes() {
        return this.project.resolve("classes");
    }

    private void compile(final Map<String, String> sources) throws IOException {
        final Path folder = Files.createDirectories(this.project.resolve("src/com/example"));
        final List<Path> files = new ArrayList<>();
        for (final Map.Entry<String, String> source : sources.entrySet()) {
            files.add(Files.writeString(folder.resolve(source.getKey() + ".java"), source.getValue()));
        }
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, Locale.ROOT, null)) {
            assertThat(compiler.getTask(new StringWriter(), manager, null, List.of("-proc:none", "-d",
                    Files.createDirectories(classes()).toString()), null, manager.getJavaFileObjectsFromPaths(files))
                    .call()).isTrue();
        }
    }
}
