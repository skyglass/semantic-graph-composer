package net.skycomposer.moneytrail;

import net.skycomposer.semanticgraph.annotation.Concept;

/** An account of a company: a narrower concept of {@link Account}, so a question about accounts includes it. */
@Concept(definition = "An account held by a company.", broader = Account.class)
public class BusinessAccount {
}
