package net.skycomposer.semanticgraph.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.semanticgraph.annotation.Datatype;
import net.skycomposer.semanticgraph.model.Attribute;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.ConceptKind;
import net.skycomposer.semanticgraph.model.SemanticModel;

class SqlArtifactsTest {
    private static final SemanticModel SHOP = new SemanticModel("urn:shop#", "shop", List.of(new Concept("Customer",
            "com.example.Customer", ConceptKind.AGGREGATE, "", "", List.of(), new Attribute("customerId",
                    Datatype.TEXT, true), List.of(new Attribute("fullName", Datatype.TEXT, true)), List.of(),
            List.of(), false)), List.of());

    @TempDir
    private Path classes;

    @Test
    void readsNoModelAndNoQueriesWhereThereAreNone() {
        assertThat(SqlArtifacts.compiledModel(this.classes).concepts()).isEmpty();
        assertThat(SqlArtifacts.checkNativeQueries(SHOP, this.classes.resolve("none"))).isEmpty();
    }
}
