# Open Issues

| ID | Question | Owner |
|---|---|---|
| OI-1 | How does Apache AGE take the `cypher()` parameter map through `sgc-jdbc` and the gateway: a plain `?` bound as text, a cast to `agtype`, or literals? AGE requires the third argument to be a parameter of a prepared statement. | `prove-the-generated-statements-through-a-real-gateway` |
| OI-2 | Are AGE's `cypher()` writes replicable through the gateway's transaction log, or must each database project its own graph from the relational state (ADR-18)? Ask the reference project's statement support catalog. | `create-the-property-graph-through-the-gateway` |
| OI-3 | The `sgc: async` marker chooses the write mode of the statement's transaction. What does the gateway do with a transaction that writes an aggregate with asynchronous writes and one without? | `prove-the-generated-statements-through-a-real-gateway` |
| OI-5 | Where does a governance policy run: in SQL Gateway Composer, which every statement passes, or in the library before it sends a statement? | `attach-governance-policies-to-concepts-and-attributes` |
| OI-6 | Does the gateway apply a client's buffered asynchronous writes and the DDL of a migration in the order of its transaction log, so writes buffered before the migration are applied before it? Decided (maintainer, 2026-12-16): no pause and no drain for any version; a version removes only elements the deployed client no longer uses, and the build fails otherwise; the client's Spring Boot Flyway runs the scripts at startup through the gateway, and the library only writes them. | `switch-a-client-application-to-a-new-model-version-through-the-gateway` |
| OI-7 | Does the gateway reach its transaction log in S3 and Vault with the AWS default credential chain (the host's instance role), so no access key is configured? Ask the reference project's object storage and Vault configuration. | `deploy-the-demo-and-its-gateways-through-a-safe-pipeline` |
| OI-10 | Can SQL Gateway Composer register a schema configuration and map a Keycloak client's tokens to a database role at run time, through an administration API, so the provisioner adds a workspace without a restart? | `provision-a-workspace-for-every-registered-account` |
| OI-4 | Which example of the book drives the product? | `specify-the-driving-example-from-the-book` |

## Notes for SQL Gateway Composer

* Multi-tenant administration for the workspace studio (ADR-27, OI-10): an administration API that adds and removes a
  schema configuration and maps an OpenID client's tokens to a database role limited to that schema, without a
  restart, and refuses a statement of one workspace's login on another workspace's schema.

* Model version switches (ADR-23, ADR-24, OI-6) need no pause and no new marker: a version removes only elements the
  deployed client no longer uses. The gateway only has to apply buffered asynchronous writes and a migration's DDL in
  the order of its transaction log, which the integration test of
  `switch-a-client-application-to-a-new-model-version-through-the-gateway` proves.

* A policy enforcement point: the gateway could read the ODRL policies the library publishes with the ontology
  (`attach-governance-policies-to-concepts-and-attributes`) and refuse or mask a statement that reads governed data
  without the right grant, the way the book's governance sidecar runs beside a data product (chapter 11).

* A database provider for a native graph database (openCypher or ISO GQL) would let the graph leave PostgreSQL; until
  then the graph is Apache AGE behind the PostgreSQL provider (ADR-7).
