package net.skycomposer.semanticgraph.studio;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

class AddressGateControllerTest {
    private static final String ADA = "ada.apps.studio.example";
    private final AddressGateController gate = controller("http");

    private static AddressGateController controller(final String scheme) {
        final IdentityProvider identity = (IdentityProvider) Proxy.newProxyInstance(IdentityProvider.class
                .getClassLoader(), new Class<?>[] {IdentityProvider.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("workspaceOwnedBy")) {
                        final Person person = (Person) arguments[0];
                        return Optional.ofNullable(Map.of("ada-subject", "ada", "bo-subject", "bo").get(person
                                .subject())).map(WorkspaceName::new);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        return new AddressGateController(new AddressGate(Clock.systemUTC()), identity, new StudioSettings("jdbc:sgc:x",
                "apps.studio.example", null, null, null, new StudioSettings.Gate("http://studio.example", scheme)));
    }

    private static DefaultOidcUser person(final String subject) {
        return new DefaultOidcUser(java.util.List.of(), new OidcIdToken("token", Instant.now(), Instant.now()
                .plusSeconds(60), Map.of("sub", subject, "email", subject + "@example.com")));
    }

    private String sessionOf(final String subject, final String host) {
        final ResponseEntity<String> admitted = this.gate.addressLogin(person(subject), host, "/orders?page=2");
        assertThat(admitted.getStatusCode().value()).isEqualTo(302);
        final String location = admitted.getHeaders().getFirst(HttpHeaders.LOCATION);
        assertThat(location).startsWith("http://" + host + "/_studio/claim?ticket=");
        final ResponseEntity<Void> claimed = this.gate.gate(host, location.substring(("http://" + host).length()),
                "text/html", "");
        assertThat(claimed.getStatusCode().value()).isEqualTo(302);
        assertThat(claimed.getHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("http://" + host + "/orders?page=2");
        final String cookie = claimed.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith("studio-gate=").contains("HttpOnly", "SameSite=Lax", "Path=/")
                .doesNotContainIgnoringCase("domain=").doesNotContain("Secure");
        return cookie.split(";", 2)[0];
    }

    @Test
    void letsAMemberThroughWithoutTheGatesCookie() {
        final String session = sessionOf("ada-subject", ADA);
        final ResponseEntity<Void> answer = this.gate.gate(ADA, "/orders", "*/*", "theme=dark; " + session
                + "; cart=3");
        assertThat(answer.getStatusCode().value()).isEqualTo(200);
        assertThat(answer.getHeaders().getFirst(HttpHeaders.COOKIE)).isEqualTo("theme=dark; cart=3");
    }

    @Test
    void refusesAnotherAccountAtTheLoginAndAtTheGate() {
        assertThat(this.gate.addressLogin(person("bo-subject"), ADA, "/").getStatusCode().value()).isEqualTo(403);
        assertThat(this.gate.addressLogin(person("cy-subject"), ADA, "/").getStatusCode().value()).isEqualTo(403);
        final String bo = sessionOf("bo-subject", "bo.apps.studio.example");
        assertThat(this.gate.gate(ADA, "/", "text/html", bo).getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void sendsABrowserToTheLoginAndAnswersAnyOtherClient401() {
        final ResponseEntity<Void> browser = this.gate.gate(ADA, "/orders?page=2", "text/html,*/*", "");
        assertThat(browser.getStatusCode().value()).isEqualTo(302);
        assertThat(URLDecoder.decode(browser.getHeaders().getFirst(HttpHeaders.LOCATION), StandardCharsets.UTF_8))
                .isEqualTo("http://studio.example/address-login?host=" + ADA + "&return=/orders?page=2");
        final ResponseEntity<Void> client = this.gate.gate(ADA, "/orders", "application/json", "studio-gate=forged");
        assertThat(client.getStatusCode().value()).isEqualTo(401);
        assertThat(client.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
    }

    @Test
    void refusesAHostOutsideTheApplicationDomainAndAnUnknownTicket() {
        assertThat(this.gate.gate("evil.example", "/", "text/html", "").getStatusCode().value()).isEqualTo(403);
        assertThat(this.gate.gate(null, "/", "text/html", "").getStatusCode().value()).isEqualTo(403);
        assertThat(this.gate.gate("-x.apps.studio.example", "/", "text/html", "").getStatusCode().value())
                .isEqualTo(403);
        assertThat(this.gate.gate(ADA, "/_studio/claim?ticket=unknown", "text/html", "").getStatusCode().value())
                .isEqualTo(403);
        assertThat(this.gate.addressLogin(person("ada-subject"), "evil.example", "/").getStatusCode().value())
                .isEqualTo(403);
    }

    @Test
    void sendsNobodyToAnotherHost() {
        assertThat(AddressGateController.safe("//evil.example/x")).isEqualTo("/");
        assertThat(AddressGateController.safe("https://evil.example")).isEqualTo("/");
        assertThat(AddressGateController.safe("/\\evil.example")).isEqualTo("/");
        assertThat(AddressGateController.safe(null)).isEqualTo("/");
        assertThat(AddressGateController.safe("/orders")).isEqualTo("/orders");
    }

    @Test
    void namesItsCookieWithTheHostPrefixOverHttps() {
        assertThat(controller("https").cookieName()).isEqualTo("__Host-studio-gate");
        assertThat(this.gate.cookieName()).isEqualTo("studio-gate");
    }
}
