package net.skycomposer.semanticgraph.studio;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

/**
 * The gate the ingress controller asks before it passes a request to a workspace's address
 * (refuse-other-accounts-at-a-workspaces-address): 200 for a member of the workspace's account, 403 for any other
 * account, and, without a login, a redirect to the studio's login for a browser and 401 for any other client. The
 * login ends at the address itself, where the gate sets a cookie for that host only and removes it from every request
 * it lets through.
 */
@RestController
public class AddressGateController {
    /** The path of a workspace's address where a ticket is claimed; the application never sees it. */
    static final String CLAIM = "/_studio/claim";
    private final AddressGate gate;
    private final IdentityProvider identity;
    private final StudioSettings settings;

    /**
     * @param gate     the gate's tickets and sessions
     * @param identity the identity provider, which knows whose workspace is whose
     * @param settings the studio's settings
     */
    public AddressGateController(final AddressGate gate, final IdentityProvider identity,
            final StudioSettings settings) {
        this.gate = gate;
        this.identity = identity;
        this.settings = settings;
    }

    /**
     * Asked by the ingress controller with the request's host, path, and cookies (a forward authentication).
     *
     * @param host    the requested host
     * @param uri     the requested path and query
     * @param accept  what the client accepts
     * @param cookies the request's cookies
     * @return the gate's answer; on 200 its {@code Cookie} header replaces the request's, without the gate's cookie
     */
    @GetMapping("/_studio/gate")
    public ResponseEntity<Void> gate(@RequestHeader(name = "X-Forwarded-Host", required = false) final String host,
            @RequestHeader(name = "X-Forwarded-Uri", defaultValue = "/") final String uri,
            @RequestHeader(name = HttpHeaders.ACCEPT, defaultValue = "") final String accept,
            @RequestHeader(name = HttpHeaders.COOKIE, defaultValue = "") final String cookies) {
        final Optional<String> slug = slugOf(host);
        if (slug.isEmpty()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        final String path = uri.split("\\?", 2)[0];
        if (path.equals(CLAIM)) {
            return claim(host, slug.get(), UriComponentsBuilder.fromUriString(uri).build().getQueryParams());
        }
        final Optional<AddressGate.Admission> admission = this.gate.admission(cookie(cookies, cookieName()));
        if (admission.isPresent()) {
            if (!admission.get().slug().equals(slug.get())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
            return ResponseEntity.ok().header(HttpHeaders.COOKIE, without(cookies, cookieName())).build();
        }
        if (!accept.contains("text/html")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.WWW_AUTHENTICATE,
                    "Bearer realm=\"workspace\"").build();
        }
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, this.settings.gate().studioUrl()
                + "/address-login?host=" + encode(host) + "&return=" + encode(safe(uri))).build();
    }

    /**
     * On the studio's own host, with the studio's login: admits the person to the address of their own workspace only.
     *
     * @param person  the logged-in person
     * @param host    the address they asked for
     * @param back    where they go back to at that address
     * @return a redirect to the address with a ticket, or 403 for an address of another account's workspace
     */
    @GetMapping("/address-login")
    public ResponseEntity<String> addressLogin(@AuthenticationPrincipal final OidcUser person,
            @RequestParam("host") final String host, @RequestParam(name = "return", defaultValue = "/")
            final String back) {
        final Optional<String> slug = slugOf(host);
        final Optional<WorkspaceName> own = this.identity.workspaceOwnedBy(new Person(person.getSubject(), person
                .getEmail()));
        if (slug.isEmpty() || own.isEmpty() || !own.get().slug().equals(slug.get())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("You are not a member of this workspace.");
        }
        final String ticket = this.gate.ticket(person.getSubject(), own.get());
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, this.settings.gate().scheme()
                + "://" + host + CLAIM + "?ticket=" + encode(ticket) + "&return=" + encode(safe(back))).build();
    }

    private ResponseEntity<Void> claim(final String host, final String slug,
            final org.springframework.util.MultiValueMap<String, String> query) {
        final Optional<String> session = this.gate.claim(query.getFirst("ticket"), slug);
        if (session.isEmpty()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        final ResponseCookie cookie = ResponseCookie.from(cookieName(), session.get()).path("/").httpOnly(true)
                .secure(this.settings.gate().secure()).sameSite("Lax").maxAge(AddressGate.SESSION).build();
        final String back = safe(Optional.ofNullable(query.getFirst("return")).map(value -> java.net.URLDecoder
                .decode(value, StandardCharsets.UTF_8)).orElse("/"));
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.SET_COOKIE, cookie.toString()).header(
                HttpHeaders.LOCATION, this.settings.gate().scheme() + "://" + host + back).build();
    }

    /** @return the gate's cookie: host-only, with the {@code __Host-} prefix over HTTPS */
    String cookieName() {
        return this.settings.gate().secure() ? "__Host-studio-gate" : "studio-gate";
    }

    private Optional<String> slugOf(final String host) {
        if (host == null) {
            return Optional.empty();
        }
        final String name = host.split(":", 2)[0].toLowerCase(java.util.Locale.ROOT);
        final String suffix = "." + this.settings.applicationDomain();
        if (!name.endsWith(suffix)) {
            return Optional.empty();
        }
        final String slug = name.substring(0, name.length() - suffix.length());
        return slug.matches("[a-z0-9]([a-z0-9-]*[a-z0-9])?") ? Optional.of(slug) : Optional.empty();
    }

    /** @return a path of the same address, never another host: anything else goes back to {@code /} */
    static String safe(final String back) {
        return back != null && back.startsWith("/") && !back.startsWith("//") && !back.contains("\\") ? back : "/";
    }

    static String cookie(final String cookies, final String name) {
        return Arrays.stream(cookies.split(";")).map(String::strip).filter(pair -> pair.startsWith(name + "="))
                .map(pair -> pair.substring(name.length() + 1)).findFirst().orElse(null);
    }

    static String without(final String cookies, final String name) {
        return Arrays.stream(cookies.split(";")).map(String::strip).filter(pair -> !pair.isEmpty() && !pair
                .startsWith(name + "=")).collect(Collectors.joining("; "));
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
