package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;

class ReleaseUsesTest {
    private static final Concept CUSTOMER = new Concept("Customer", "x.Customer", ConceptKind.AGGREGATE, "", "",
            List.of(), new Attribute("customerId", Datatype.TEXT, true), List.of(new Attribute("fullName",
                    Datatype.TEXT, false), new Attribute("nickname", Datatype.TEXT, false, "2", "fullName"),
                    new Attribute("title", Datatype.TEXT, false, "2", "")), List.of(), List.of(), false);

    // [utest -> dsn~every-model-version-switches-without-a-pause~1]
    @Test
    void readsTheUsesOfTheHighestReleaseAndLeavesOutTheDeprecatedAttributesItNoLongerUses(@TempDir final Path classes)
            throws IOException {
        final Path releases = Files.createDirectories(classes.resolve("META-INF/semantic-graph/releases"));
        Files.writeString(releases.resolve("uses-2.json"), "{\"release\": \"2\", \"uses\": {\"Customer.nickname\": "
                + "[\"x.Report.print:3\"], \"Customer.title\": [\"x.Report.print:4\"]}}");
        Files.writeString(releases.resolve("uses-10.json"), "{\"release\": \"10\", \"uses\": {\"Customer.title\": "
                + "[\"x.Report.print:4\"]}}");
        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, null)) {
            final ReleaseUses uses = ReleaseUses.of(loader).orElseThrow();

            assertThat(uses.release()).isEqualTo("10");
            assertThat(uses.leftOut(CUSTOMER)).isEqualTo(Set.of("nickname"));
        }
    }

    @Test
    void findsNoUsesWithoutAUsesFile(@TempDir final Path classes) throws IOException {
        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, null)) {
            assertThat(ReleaseUses.of(loader)).isEmpty();
        }
    }
}
