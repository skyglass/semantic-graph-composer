package net.skycomposer.semanticgraph.studio;

import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import net.skycomposer.semanticgraph.workspaces.AccountRegistrar;
import net.skycomposer.semanticgraph.workspaces.IdentityProvider;
import net.skycomposer.semanticgraph.workspaces.KeycloakIdentityProvider;
import net.skycomposer.semanticgraph.workspaces.KubernetesCluster;
import net.skycomposer.semanticgraph.workspaces.PostgresqlDatabaseAdministrator;
import net.skycomposer.semanticgraph.workspaces.WorkspaceProvisioner;
import net.skycomposer.semanticgraph.workspaces.WorkspaceQuota;

/** The account registrar of a running studio, from its settings; a test gives its own instead. */
@Configuration
public class StudioConfiguration {
    /**
     * @param settings the studio's settings
     * @return the identity provider of the studio's realm
     */
    @Bean
    @ConditionalOnMissingBean
    IdentityProvider identityProvider(final StudioSettings settings) {
        final StudioSettings.Keycloak keycloak = settings.keycloak();
        return new KeycloakIdentityProvider(keycloak.server(), keycloak.realm(), keycloak.provisionerClientId(),
                keycloak.provisionerSecret());
    }

    /**
     * @param settings the studio's settings
     * @param identity the identity provider
     * @return the account registrar, which provisions a person's workspace at their first login
     */
    @Bean
    @ConditionalOnMissingBean
    AccountRegistrar accountRegistrar(final StudioSettings settings, final IdentityProvider identity) {
        final PGSimpleDataSource administrator = new PGSimpleDataSource();
        administrator.setUrl(settings.database().url());
        administrator.setUser(settings.database().user());
        administrator.setPassword(settings.database().password());
        return new AccountRegistrar(identity, new WorkspaceProvisioner(new PostgresqlDatabaseAdministrator(
                administrator, settings.database().applyLogin(), settings.database().tokenGroup()),
                new KubernetesCluster(new KubernetesClientBuilder().build(), settings.cluster().gatewayNamespace(),
                        settings.cluster().ingressNamespace()), identity, WorkspaceQuota.DEFAULT,
                settings.gatewayUrl()));
    }

    /** @return the gate of the workspaces' addresses */
    @Bean
    @ConditionalOnMissingBean
    AddressGate addressGate() {
        return new AddressGate(java.time.Clock.systemUTC());
    }

    /**
     * @param registrar the account registrar
     * @return the registration the admin UI runs at a person's login
     */
    @Bean
    AccountRegistration accountRegistration(final AccountRegistrar registrar) {
        return registrar::register;
    }
}
