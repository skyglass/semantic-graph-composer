# Glossary

| Term | Meaning |
|---|---|
| Semantic knowledge graph | a knowledge graph built on an ontology: its instances follow the ontology's concepts, relationships, and rules |
| Ontology | a formal, logical model of a subject area: concepts, relationships, and rules; published here as OWL 2 in Turtle |
| Semantic model | the compiled form of the annotations: the one source of the ontology, the relational schema, the property graph, and every statement (`SemanticModel`) |
| Concept | a kind of thing of the subject area, such as `Customer`; an OWL class (`Concept`) |
| Stated fact | a fact or rule written down: a row of `model.md`, a scenario's example, a stored row; in an ontology, an assertion |
| Inferred fact | a fact nobody stated but which follows from the stated ones, such as an inverse, a transitive link, a derived relationship, or the domain model inferred from scenarios |
| Reasoner | what infers the facts that follow and refuses statements that contradict each other, naming them; the build for the specification (ADR-41), the translated queries for the data (ADR-22) |
| Inconsistency | statements that cannot all hold, such as two cardinalities of one relationship, or a stale save at apply |
| Open world | a missing fact is unknown, as in OWL |
| Closed world | a missing fact is false, as in Gherkin, SQL, and shapes; every store of the library answers closed-world |
| Kind | a concept's building block in domain-driven design: aggregate, entity, value object, or a concept of the taxonomy only (`ConceptKind`) |
| Aggregate | a concept whose instances are saved in one transaction and referenced by identity only |
| Entity | a concept with identity inside an aggregate (the domain-driven design meaning; in ontologies, "entity" means any named thing: a class, a property, an individual) |
| Value object | a concept without identity, kept inside its owner |
| Taxonomy | the broader-narrower hierarchy of concepts (`@Concept(broader = ...)`, `rdfs:subClassOf`) |
| Attribute | a named value of a datatype of a concept; an OWL datatype property |
| Relationship | a named, directed link from a concept to a target concept, with cardinality, inverse, transitivity, and symmetry; an OWL object property and a graph edge |
| Business rule | a rule of a concept in the words of the domain experts, with the trace ID of its specification |
| Domain event | a fact that happened to an aggregate, with its version |
| Event row | a domain event as stored in its aggregate's event table, identified by the aggregate, its identity, the aggregate version, and the event's sequence in the change; written in the change's transaction |
| Recording time | the moment the client application recorded a domain event, taken from the client, not from the gateway's later apply |
| Schema generation | the version of what the library's SQL module writes for a semantic model (`SqlDatabase.SCHEMA_GENERATION`); every released model records the one its migration was written with, so that migration stays as released and the next one adds what a newer generation brings (ADR-39) |
| Closing event | the domain event recorded when an aggregate is deleted, at the version its deletion advances to |
| Tombstone | the row of a deleted aggregate with asynchronous writes and a version, kept at its next version with `deleted_at`: found by no read as what a query asks for, refused every later write, its identity never used again (ADR-36) |
| Append-only aggregate | an aggregate that is only inserted, once, and never changed or deleted, such as a receipt: a correction is a new aggregate that names the one it corrects; the database refuses every update and delete of its rows (ADR-43) |
| Semantic query | a question in the words of the semantic model: start at a concept, filter, follow relationships, select (`SemanticQuery`) |
| Path length | how many steps a semantic query follows a relationship: one, or from 1 to an optional maximum; a transitive relationship's own is any number (`PathLength`) |
| Reached set | the identities a path of more than one step reaches, each expanded once, so a cycle ends the recursion; the recursive SQL of a path (`follow-transitive-relationships-with-recursive-sql`) |
| Query limits | the most rows a semantic query may answer, the largest maximum of a path, and how long a query with a path may run; past one, the query is refused (`QueryLimits`, `semantic-graph.query.*`) |
| Semantic graph query language | the read-only subset of openCypher over the ontology's own names: one `MATCH` of a path, filters on its start, `RETURN DISTINCT` of the last node's attributes; parsed into a semantic query and answered by the database plugin's SQL (ADR-42, ADR-57) |
| Query language | a language a client application may ask in, a plugin that only parses its text into a semantic query (ADR-42) |
| Declared query | a read written in the semantic graph query language on a method of the library's repository (`@SemanticGraphQuery`, planned) |
| Property graph | vertices and edges with properties; here a view of the generated tables, its concepts the nodes and its relationships the edges, asked in openCypher and answered by each database plugin's SQL (ADR-57) |
| Asynchronous write | a write that SQL Gateway Composer answers once it is durable in its write log and applies later in a batch |
| Aggregate version | the number of saves of an aggregate, 1 after its first; every save writes the version it loaded plus one (`@AggregateVersion`) |
| Idempotency key | the key a transaction of asynchronous writes is sent with, `<Aggregate>:<identity>:<version>`; the gateway applies a resend with the same key once |
| Database plugin | the module that generates one database's SQL, found on the class path of the application and of the build, and chosen by the configured database, the only plugin there, or the database the connection reports |
| Connection kind | which connection a data source reaches: SQL Gateway Composer, or the database itself through its own driver, on which every aggregate is written synchronously |
| Aggregate repository | the library's own way to save, find, and delete an aggregate without an ORM (`SemanticGraphRepository`) |
| SQL Gateway Composer | the reference project: a scalable SQL gateway with buffered asynchronous writes, Raft, and a transaction log in S3-compatible storage |
| `sgc-jdbc` | the JDBC driver of SQL Gateway Composer (`jdbc:sgc:`) |
| Checkpoint | the current state of the analytical database at a position of the gateway's transaction log |
| Preferred label, synonym | the name of a concept in one language (`skos:prefLabel`), and the other names domain experts use for it (`skos:altLabel`) |
| Ontology module | the ontology of one bounded context, with its own IRI, importing the modules and standard vocabularies it reuses |
| Polyseme | a term that two bounded contexts use with related but different meanings; two concepts narrower than a shared concept, never subclasses of one class |
| Concept scheme | a governed taxonomy of tags (SKOS), published with the ontology; an aggregate is tagged with its concepts |
| Qualified relationship | a relationship with attributes of its own, such as the start date of an employment; an n-ary relation in the ontology |
| Shape | a closed-world check derived from the ontology (SHACL): datatype, cardinality, required attribute |
| Quality level | raw, validated, or published: how far an instance has passed its shapes; each level is a named graph |
| Named graph | one layer of the graph kept apart from the others: the schema, a quality level, or provenance (`separate-schema-instances-and-provenance-into-named-graphs`) |
| Provenance | who changed what, when, and by which activity (PROV-O); derived from the domain events |
| Model version | the version of the semantic model a client was built with and a database has |
| Deprecated element | a concept, attribute, or relationship marked `@Deprecated(forRemoval = true)`: still stored, `owl:deprecated` in the ontology, a compile-time warning for every client that uses it |
| Breaking version | a model version that removes elements deprecated in an earlier version and no longer used by the deployed client; it switches without a pause, like every version |
| Workspace studio | the software-as-a-service tool that runs the delivery pipeline for registered accounts, deployed with SQL Gateway Composer |
| Workspace | an account's own database schema behind the gateway, container namespace, and address |
| Workspace client | the Keycloak client a workspace's application logs in to the gateway with: its tokens name the workspace's database role, and its namespace keeps its ID and secret, the token endpoint, the gateway's URL, and the role in the Secret `workspace-client`; the role itself has no password |
| Address gate | the studio's check, asked by the ingress controller before every request to a workspace's address: it lets in only the members of the workspace's account, after a login for that address that sets a cookie for that host only, which the application never receives |
| Admin UI | the workspace studio's page where a logged-in person sees their own workspace: its schema, namespace, database role, client, the gateway's URL, and the application's address; never a secret |
| Account registrar | gives a person a workspace of their own at their first login to the studio: the group they own, the workspace's client, and its schema and namespace |
| Workspace provisioner | turns a workspace request into its schema and role behind the gateway and its namespace in the cluster, and finishes a provisioning that stopped |
| Canonical specification | the repository layout and formats the studio reads: features, requirements, scenarios, models, decisions, processes, the model version |
| Standard checks | the checks every pushed version must pass before it can be deployed |
| Governance policy | a rule about who may use data and how, such as personal data under the GDPR (ODRL) |
| Next step | what a caller does after an error the library raised while the application ran: retry the same call, find the aggregate again, fix the input, or fix the deployment |
