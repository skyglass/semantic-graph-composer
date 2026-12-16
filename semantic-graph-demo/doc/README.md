# Money Trail

The driving example of the semantic graph composer (OS-1): a small bank, "follow the money, ask the graph, rewind the
past". It is laid out as a client application of the library:

* [`backlog/`](backlog/) holds the bank's own issues, with acceptance criteria;
* [`specification/`](specification/) holds a requirement and its scenarios per issue, traced by the demo's own
  OpenFastTrace run;
* [`model.md`](model.md) is the domain model derived from the scenarios;
* `src/main/java` is the annotated model, written by hand and reviewed as the expected output that
  `generate-the-semantic-model-from-the-specification` must reproduce from the backlog and the model.

Every scenario is `@pending` until the library issue named in its comment makes it work; the story of the demo
script is in the library's backlog issue `demonstrate-a-client-application-generated-from-its-backlog`. All names
and numbers are made up.

```bash
./mvnw install -DskipTests                              # the library, from the repository's root
./mvnw -f semantic-graph-demo/pom.xml verify            # the model, its tests, and the demo's trace
# through a real gateway (after scripts/build-pinned-gateway.sh and source scripts/testcontainers-env.sh):
./mvnw install -DskipTests -Psql-gateway-composer
./mvnw -f semantic-graph-demo/pom.xml verify -Psql-gateway-composer
```
