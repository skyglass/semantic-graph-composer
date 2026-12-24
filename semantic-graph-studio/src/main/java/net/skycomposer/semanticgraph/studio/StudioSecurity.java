package net.skycomposer.semanticgraph.studio;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/** The login with Keycloak: the session lives in the backend, the browser holds no token (A2, A7). */
@Configuration
public class StudioSecurity {
    /** The registration of the studio's client. */
    static final String REGISTRATION = "keycloak";

    /**
     * @param http the security of the studio's web endpoints
     * @return the filter chain: every page and endpoint needs a login, except the health the probes of its pod ask
     *         for; the JSON answers 401 without one
     * @throws Exception when the chain cannot be built
     */
    @Bean
    SecurityFilterChain studioFilterChain(final HttpSecurity http) throws Exception {
        final PathPatternRequestMatcher api = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
        return http.authorizeHttpRequests(requests -> requests.requestMatchers("/actuator/health",
                "/actuator/health/liveness", "/actuator/health/readiness", "/_studio/gate").permitAll().anyRequest()
                .authenticated())
                .oauth2Login(Customizer.withDefaults())
                .logout(logout -> logout.logoutSuccessUrl("/"))
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), api))
                .csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse()))
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; frame-ancestors 'none'; form-action 'self'")))
                .build();
    }

    /**
     * Without discovery at start: the issuer the tokens name may not be reachable from the studio.
     *
     * @param settings the studio's settings
     * @return the studio's client of the realm
     */
    @Bean
    ClientRegistrationRepository clientRegistrations(final StudioSettings settings) {
        final StudioSettings.Keycloak keycloak = settings.keycloak();
        final String endpoints = keycloak.realmUrl() + "/protocol/openid-connect";
        return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId(REGISTRATION)
                .clientId(keycloak.clientId()).clientSecret(keycloak.clientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}").scope("openid", "email")
                .authorizationUri(keycloak.issuer() + "/protocol/openid-connect/auth")
                .tokenUri(endpoints + "/token").jwkSetUri(endpoints + "/certs").userInfoUri(endpoints + "/userinfo")
                .userNameAttributeName("sub").issuerUri(keycloak.issuer()).clientName("Keycloak").build());
    }
}
