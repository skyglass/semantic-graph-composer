package net.skycomposer.semanticgraph.gateway.workspaces;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A person's browser without a screen: it keeps its cookies (also those Keycloak marks secure, since the test realm runs
 * over HTTP), follows redirects itself, and fills in Keycloak's login form. Keycloak names itself {@code keycloak:8080}, as the database reaches it; the browser reaches it through the
 * mapped port instead.
 */
final class AdminUiBrowser {
    private static final Pattern FORM = Pattern.compile("<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"");
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private final Map<String, String> cookies = new LinkedHashMap<>();
    /** Every {@code Set-Cookie} the browser received, with its attributes. */
    final java.util.List<String> received = new java.util.ArrayList<>();
    private final String keycloak;

    /**
     * @param keycloak Keycloak's address through the mapped port
     */
    AdminUiBrowser(final String keycloak) {
        this.keycloak = keycloak;
    }

    /**
     * @param studio   the studio's address
     * @param email    the person
     * @param password their password
     * @return the answer of {@code GET /api/workspace} after the login
     */
    HttpResponse<String> logInAndOpenTheWorkspace(final String studio, final String email, final String password) {
        HttpResponse<String> answer = follow(get(studio + "/"));
        final Matcher form = FORM.matcher(answer.body());
        if (!form.find()) {
            throw new IllegalStateException("Keycloak showed no login form: " + answer.statusCode());
        }
        final String action = reachable(form.group(1).replace("&amp;", "&"));
        answer = follow(send(HttpRequest.newBuilder(URI.create(action)).header("Content-Type",
                "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString("username=" + encode(
                        email) + "&password=" + encode(password) + "&credentialId="))));
        if (answer.statusCode() != 200) {
            throw new IllegalStateException("The login of " + email + " ended with " + answer.statusCode() + " at "
                    + answer.uri().getPath() + ": " + answer.body().replaceAll("(?s)<head.*?</head>|<script.*?</script>",
                            " ").replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip());
        }
        return get(studio + "/api/workspace");
    }

    /**
     * @param url a page or endpoint
     * @return its answer, without following a redirect
     */
    HttpResponse<String> get(final String url) {
        return send(HttpRequest.newBuilder(URI.create(reachable(url))).header("Accept",
                "text/html,application/json").GET());
    }

    private HttpResponse<String> follow(final HttpResponse<String> first) {
        HttpResponse<String> answer = first;
        for (int hop = 0; hop < 10 && answer.statusCode() / 100 == 3; hop++) {
            final URI next = answer.uri().resolve(answer.headers().firstValue("Location").orElseThrow());
            answer = get(next.toString());
        }
        return answer;
    }

    private String reachable(final String url) {
        return url.replace("http://keycloak:8080", this.keycloak);
    }

    private HttpResponse<String> send(final HttpRequest.Builder request) {
        try {
            if (!this.cookies.isEmpty()) {
                request.header("Cookie", this.cookies.entrySet().stream().map(cookie -> cookie.getKey() + "="
                        + cookie.getValue()).collect(Collectors.joining("; ")));
            }
            final HttpResponse<String> answer = this.http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            for (final String set : answer.headers().allValues("Set-Cookie")) {
                this.received.add(set);
                final String pair = set.split(";", 2)[0];
                final int equals = pair.indexOf('=');
                final String name = pair.substring(0, equals).strip();
                final String value = pair.substring(equals + 1).strip();
                if (value.isEmpty() || set.toLowerCase(java.util.Locale.ROOT).contains("max-age=0")) {
                    this.cookies.remove(name);
                } else {
                    this.cookies.put(name, value);
                }
            }
            return answer;
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
