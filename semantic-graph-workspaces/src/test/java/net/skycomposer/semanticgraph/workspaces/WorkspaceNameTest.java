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

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"ada@example.com,1,ada", "ada@example.org,2,ada-2",
            "Ada.Lovelace@example.com,1,ada-lovelace", "ada_1+test@example.com,1,ada-1-test", "1ada@example.com,1,ada",
            "42@example.com,1,workspace", "--@example.com,3,workspace-3",
            "abcdefghijabcdefghijabcdefghijabcdefghij@example.com,1,abcdefghijabcdefghijabcdefghijabcdef",
            "abcdefghijabcdefghijabcdefghijabcde-x@example.com,999,abcdefghijabcdefghijabcdefghijabcde-999"})
    void givesAPersonsWorkspaceTheNameOfTheirAddress(final String email, final int choice, final String slug) {
        assertThat(WorkspaceName.fromEmail(email, choice).slug()).isEqualTo(slug);
    }

    @Test
    void refusesNoName() {
        assertThatThrownBy(() -> new WorkspaceName(null)).hasMessageStartingWith("E-SGR-WSP-1");
    }
}
