/**
 * The annotations of the semantic graph composer. A client application marks the domain-driven design classes of its
 * subject area with them; at build time the semantic model processor compiles them into the semantic model and its
 * ontology, from which the SQL and graph statements are generated (ADR-2, ADR-3).
 *
 * <pre>{@code
 * @Ontology(namespace = "https://shop.example/ontology#", prefix = "shop")
 * package com.example.shop;
 *
 * @Aggregate
 * @Concept(definition = "A person or company that buys from the shop")
 * class Customer {
 *     @Identity String customerId;
 *     @Attribute(required = true) String fullName;
 *     @Relation(inverse = "placedBy") List<Order> placed;
 * }
 * }</pre>
 */
package net.skycomposer.semanticgraph.annotation;
