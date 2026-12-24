package net.skycomposer.semanticgraph.studio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceClient;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

class WorkspaceControllerTest {
    private static final StudioSettings SETTINGS = new StudioSettings("jdbc:sgc://gateway.example:8443/semantic_graph",
            "apps.studio.example", null, null, null, null);

    // [utest -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    @Test
    void showsThePersonsOwnWorkspaceWithoutTheSecret() {
        final ResponseEntity<Object> answer = new WorkspaceController(registrar(new Identity(false)), new Identity(
                false), SETTINGS).workspace(person("subject-of-ada", "ada@example.com"));
        assertThat(answer.getStatusCode().value()).isEqualTo(200);
        final WorkspaceController.WorkspaceView view = (WorkspaceController.WorkspaceView) answer.getBody();
        assertThat(view.workspace()).isEqualTo("ada");
        assertThat(view.schema()).isEqualTo("ws_ada");
        assertThat(view.namespace()).isEqualTo("ws-ada");
        assertThat(view.role()).isEqualTo("ws_ada");
        assertThat(view.clientId()).isEqualTo("ws-ada-app");
        assertThat(view.gatewayUrl()).isEqualTo(SETTINGS.gatewayUrl());
        assertThat(view.applicationAddress()).isEqualTo("https://ada.apps.studio.example");
        assertThat(view.applicationServed()).isFalse();
        assertThat(view.nextSteps()).isNotEmpty().allSatisfy(step -> assertThat(step.available()).isFalse());
        assertThat(view.toString()).doesNotContain("the-client-secret");
    }

    @Test
    void answersARefusalWithItsCodeAndMitigation() {
        final ResponseEntity<Object> answer = new WorkspaceController(registrar(new Identity(true)), new Identity(
                true), SETTINGS).workspace(person("subject-of-bo", "bo@example.com"));
        assertThat(answer.getStatusCode().value()).isEqualTo(503);
        final WorkspaceController.Refusal refusal = (WorkspaceController.Refusal) answer.getBody();
        assertThat(refusal.code()).isEqualTo("E-SGR-WSP-5");
        assertThat(refusal.message()).contains("Keycloak refused");
        assertThat(refusal.nextStep()).isEqualTo("FIX_DEPLOYMENT");
    }

    private static OidcUser person(final String subject, final String email) {
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), new OidcIdToken("token",
                Instant.now(), Instant.now().plusSeconds(60), Map.of("sub", subject, "email", email)));
    }

    private static AccountRegistration registrar(final IdentityProvider identity) {
        return person -> {
            if (person.email().startsWith("bo@")) {
                throw new SemanticGraphException(ErrorMessage.of("E-SGR-WSP-5", "Keycloak refused a step of the "
                        + "registration.", "Check the client workspace-provisioner."));
            }
            return identity.workspaceOwnedBy(person).orElseThrow();
        };
    }

    /** Ada's workspace, and its client with a secret the view must never show. */
    private record Identity(boolean refusing) implements IdentityProvider {
        @Override
        public Optional<WorkspaceName> workspaceOwnedBy(final Person person) {
            return Optional.of(new WorkspaceName(person.email().substring(0, person.email().indexOf('@'))));
        }

        @Override
        public boolean claim(final WorkspaceName workspace, final Person person) {
            return true;
        }

        @Override
        public void ensureClient(final WorkspaceName workspace) {
        }

        @Override
        public WorkspaceClient client(final WorkspaceName workspace) {
            return new WorkspaceClient("ws-" + workspace.slug() + "-app", "the-client-secret",
                    "http://keycloak.example/realms/workspaces/protocol/openid-connect/token", "", workspace.schema());
        }
    }
}
