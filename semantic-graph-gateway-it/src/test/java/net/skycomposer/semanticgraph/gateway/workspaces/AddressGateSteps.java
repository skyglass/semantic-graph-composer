package net.skycomposer.semanticgraph.gateway.workspaces;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The glue of the gate at a workspace's address: it asks the studio's gate as the ingress controller does (a forward
 * authentication with the requested host, path, and the browser's cookies for that host), and follows the login
 * through the studio's own host with the person's browser.
 */
public class AddressGateSteps {
    private static final String DOMAIN = ".apps.studio.example";
    private final HttpClient ingress = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private HttpResponse<String> login;
    private HttpResponse<String> admitted;
    private String gateCookie;
    private HttpResponse<String> browserWithoutLogin;
    private HttpResponse<String> clientWithoutLogin;

    /** Asks the gate as the ingress controller does for a request to the workspace's address. */
    private HttpResponse<String> gate(final String slug, final String uri, final String accept, final String cookies) {
        final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(AdminUiSteps.studio() + "/_studio/gate"))
                .header("X-Forwarded-Host", slug + DOMAIN).header("X-Forwarded-Uri", uri).header("X-Forwarded-Proto",
                        "http").header("Accept", accept);
        if (!cookies.isEmpty()) {
            request.header("Cookie", cookies);
        }
        try {
            return this.ingress.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
        } catch (final IOException failed) {
            throw new IllegalStateException(failed);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    @When("{string} opens the address of the workspace {string}")
    public void opensTheAddress(final String email, final String slug) {
        final HttpResponse<String> first = gate(slug, "/orders?page=2", "text/html", "");
        assertThat(first.statusCode()).isEqualTo(302);
        // The browser goes to the studio's own host, where it is logged in.
        this.login = AdminUiSteps.BROWSERS.get(email).get(first.headers().firstValue("Location").orElseThrow());
        if (this.login.statusCode() != 302) {
            return;
        }
        final String claim = this.login.headers().firstValue("Location").orElseThrow();
        assertThat(claim).startsWith("http://" + slug + DOMAIN + "/_studio/claim?ticket=");
        this.admitted = gate(slug, claim.substring(("http://" + slug + DOMAIN).length()), "text/html", "");
        this.gateCookie = this.admitted.headers().firstValue("Set-Cookie").orElse("");
    }

    // [at -> scn~workspaces.workspace-isolator-let-a-member-in-at-the-workspace-s-address~1]
    @Then("the gate lets the requests to {string} through, without the gate's cookie or the studio's session cookie")
    public void letsThrough(final String slug) {
        assertThat(this.admitted.statusCode()).isEqualTo(302);
        assertThat(this.admitted.headers().firstValue("Location").orElseThrow()).isEqualTo("http://" + slug + DOMAIN
                + "/orders?page=2");
        assertThat(this.gateCookie).startsWith("studio-gate=").contains("HttpOnly").doesNotContainIgnoringCase(
                "domain=");
        final String session = this.gateCookie.split(";", 2)[0];
        final HttpResponse<String> through = gate(slug, "/orders", "application/json", "theme=dark; " + session);
        assertThat(through.statusCode()).isEqualTo(200);
        assertThat(through.headers().firstValue("Cookie").orElse("")).isEqualTo("theme=dark");
        // The studio's own session cookie is for the studio's host only, so a browser never sends it to an address.
        assertThat(AdminUiSteps.BROWSERS.values().stream().flatMap(browser -> browser.received.stream()).filter(
                set -> set.startsWith("JSESSIONID="))).isNotEmpty().allSatisfy(set -> assertThat(set)
                        .doesNotContainIgnoringCase("domain="));
    }

    // [at -> scn~workspaces.workspace-isolator-refuse-another-account-at-the-application-s-address~1]
    @Then("{string} is refused with 403 after logging in, and the gate refuses the session of {string} at the address of {string}")
    public void refused(final String email, final String own, final String other) {
        assertThat(this.login.statusCode()).isEqualTo(403);
        opensTheAddress(email, own);
        final String session = this.gateCookie.split(";", 2)[0];
        assertThat(gate(own, "/", "text/html", session).statusCode()).isEqualTo(200);
        assertThat(gate(other, "/", "text/html", session).statusCode()).isEqualTo(403);
    }

    @When("a request without a login comes to the address of the workspace {string}")
    public void withoutALogin(final String slug) {
        this.browserWithoutLogin = gate(slug, "/orders", "text/html,application/xhtml+xml", "");
        this.clientWithoutLogin = gate(slug, "/orders", "application/json", "studio-gate=forged");
    }

    // [at -> scn~workspaces.workspace-isolator-send-a-request-without-a-login-at-the-workspace-s-address-to-the-login~1]
    @Then("the gate sends a browser to the studio's login, and answers any other client 401")
    public void sendsToTheLogin() {
        assertThat(this.browserWithoutLogin.statusCode()).isEqualTo(302);
        assertThat(this.browserWithoutLogin.headers().firstValue("Location").orElseThrow()).startsWith(AdminUiSteps
                .studio() + "/address-login?host=gil.apps.studio.example");
        assertThat(this.clientWithoutLogin.statusCode()).isEqualTo(401);
    }
}
