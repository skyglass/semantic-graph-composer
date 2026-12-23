package net.skycomposer.semanticgraph.studio;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceClient;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

/** The logged-in person's own workspace; the first request registers their account (A4, A5). */
@RestController
public class WorkspaceController {
    private final AccountRegistration registrar;
    private final IdentityProvider identity;
    private final StudioSettings settings;

    /**
     * @param registrar the account registrar
     * @param identity  the identity provider
     * @param settings  the studio's settings
     */
    public WorkspaceController(final AccountRegistration registrar, final IdentityProvider identity,
            final StudioSettings settings) {
        this.registrar = registrar;
        this.identity = identity;
        this.settings = settings;
    }

    /**
     * The workspace is found from the person's Keycloak subject, never from the request, so no person can ask for
     * another one's.
     *
     * @param person the logged-in person
     * @return their workspace, or the refusal of its registration with its code and mitigation
     */
    // [impl -> dsn~one-schema-per-workspace-behind-the-gateway~1]
    @GetMapping("/api/workspace")
    public ResponseEntity<Object> workspace(@AuthenticationPrincipal final OidcUser person) {
        try {
            final WorkspaceName workspace = this.registrar.register(new Person(person.getSubject(), person
                    .getEmail()));
            final WorkspaceClient client = this.identity.client(workspace);
            return ResponseEntity.ok(new WorkspaceView(workspace.slug(), workspace.schema(), workspace.namespace(),
                    workspace.schema(), this.settings.gatewayUrl(), client.clientId(), client.tokenEndpoint(),
                    "https://" + workspace.slug() + "." + this.settings.applicationDomain(), false, NEXT_STEPS));
        } catch (final SemanticGraphException refused) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new Refusal(refused.code(), refused
                    .getMessage(), refused.nextStep().map(Enum::name).orElse("")));
        }
    }

    /** What a person can do next, each disabled until its issue is done (A9). */
    static final List<NextStep> NEXT_STEPS = List.of(new NextStep("Connect a GitHub repository",
            "connect-a-github-repository-to-a-workspace", false), new NextStep("Build and verify every pushed version",
                    "build-and-verify-every-pushed-version", false));

    /**
     * A person's workspace as the admin UI shows it; no secret.
     *
     * @param workspace          its name
     * @param schema             its schema
     * @param namespace          its namespace
     * @param role               its database role
     * @param gatewayUrl         the gateway's JDBC URL
     * @param clientId           its client's ID
     * @param tokenEndpoint      where the client gets its tokens
     * @param applicationAddress the address the application gets
     * @param applicationServed  whether the address is served yet
     * @param nextSteps          what the person can do next
     */
    public record WorkspaceView(String workspace, String schema, String namespace, String role, String gatewayUrl,
            String clientId, String tokenEndpoint, String applicationAddress, boolean applicationServed,
            List<NextStep> nextSteps) {
    }

    /**
     * @param title     what the person can do
     * @param issue     the backlog issue that makes it work
     * @param available whether it works yet
     */
    public record NextStep(String title, String issue, boolean available) {
    }

    /**
     * @param code     the error code
     * @param message  what happened and its mitigation
     * @param nextStep the caller's next step
     */
    public record Refusal(String code, String message, String nextStep) {
    }
}
