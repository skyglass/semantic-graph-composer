package net.skycomposer.semanticgraph.workspaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import net.skycomposer.semanticgraph.model.SemanticGraphException;

class WorkspaceNameTest {
    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    @Test
    void namesTheSchemaRoleAndNamespaceOfAWorkspace() {
        final WorkspaceName workspace = new WorkspaceName("north-sea-2");
        assertThat(workspace.schema()).isEqualTo("ws_north_sea_2");
        assertThat(workspace.namespace()).isEqualTo("ws-north-sea-2");
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "ada", "a1", "north-sea", "abcdefghijabcdefghijabcdefghijabcdefghij"})
    void admitsANameThatKeepsTheRules(final String slug) {
        assertThat(new WorkspaceName(slug).slug()).isEqualTo(slug);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Ada", "ada_1", "1ada", "-ada", "ada-", "a b", "ada;drop", "ö",
            "abcdefghijabcdefghijabcdefghijabcdefghijk"})
    void refusesANameThatBreaksTheRules(final String slug) {
        assertThatThrownBy(() -> new WorkspaceName(slug)).isInstanceOf(SemanticGraphException.class)
                .hasMessageStartingWith("E-SGR-WSP-1");
    }

    @Test
    void refusesNoName() {
        assertThatThrownBy(() -> new WorkspaceName(null)).hasMessageStartingWith("E-SGR-WSP-1");
    }
}
