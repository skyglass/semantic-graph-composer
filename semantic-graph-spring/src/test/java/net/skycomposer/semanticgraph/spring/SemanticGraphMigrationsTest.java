package net.skycomposer.semanticgraph.spring;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

class SemanticGraphMigrationsTest {
    // [utest -> dsn~every-model-version-switches-without-a-pause~1]
    @Test
    void startsAgainstItsOwnReleaseOrTheNextAndRefusesOneTwoReleasesAhead() {
        assertThatCode(() -> SemanticGraphMigrations.refuseADatabaseTooFarAhead("shop", List.of("1", "2"), List.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> SemanticGraphMigrations.refuseADatabaseTooFarAhead("shop", List.of("1", "2"),
                List.of("3"))).doesNotThrowAnyException();
        assertThatThrownBy(() -> SemanticGraphMigrations.refuseADatabaseTooFarAhead("shop", List.of("1", "2"),
                List.of("3", "4"))).isInstanceOf(SemanticGraphException.class)
                .hasMessageStartingWith("E-SGR-SPR-6").hasMessageContaining("release 4")
                .hasMessageContaining("client's release 2").hasMessageContaining("release 3 or later");
    }
}
