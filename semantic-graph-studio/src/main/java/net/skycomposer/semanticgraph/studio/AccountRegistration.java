package net.skycomposer.semanticgraph.studio;

import net.skycomposer.semanticgraph.workspaces.Person;
import net.skycomposer.semanticgraph.workspaces.WorkspaceName;

/** Registers a person's account at their login, or finds it: the account registrar, as the admin UI uses it. */
@FunctionalInterface
public interface AccountRegistration {
    /**
     * @param person the logged-in person
     * @return their workspace
     */
    WorkspaceName register(Person person);
}
