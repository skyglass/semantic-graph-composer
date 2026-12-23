package net.skycomposer.semanticgraph.workspaces;

/**
 * A person as Keycloak knows them.
 *
 * @param subject their Keycloak subject, which never changes
 * @param email   their e-mail address
 */
public record Person(String subject, String email) {
}
