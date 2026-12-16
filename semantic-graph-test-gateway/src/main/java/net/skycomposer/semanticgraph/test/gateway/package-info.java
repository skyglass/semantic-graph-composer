/**
 * The test kit of a client application with a real SQL Gateway Composer (ADR-32): {@link
 * net.skycomposer.semanticgraph.test.gateway.SemanticGraphTest} starts the gateway of the pinned commit in front of
 * PostgreSQL with Apache AGE once per test JVM, and gives every test class a schema and role of its own.
 */
package net.skycomposer.semanticgraph.test.gateway;
