# Money Trail

The driving example of the semantic graph composer (OS-1): a small bank, "follow the money, ask the graph, rewind the
past". It is laid out as a client application of the library:

* [`backlog/`](backlog/) holds the bank's own issues, with acceptance criteria;
* [`specification/`](specification/) holds a requirement and its scenarios per issue, traced by the demo's own
  OpenFastTrace run;
* [`model.md`](model.md) is the domain model derived from the scenarios, with its releases;
* [`glossary.md`](glossary.md) holds the bank's terms;
* `semantic-graph-maven-plugin` generates the annotated `*Base` classes from `model.md` and checks the
  specification; `src/main/java` holds only the subclasses with the behaviour, and the golden files in
  `src/test/resources/golden` are the reviewed output of the generator.

The scenarios of the OS-1 steps run through a real gateway; a scenario of a later library issue stays `@pending`
until the issue named in its comment makes it work. All names and numbers are made up.

`demo.sh` tells the story of the OS-1 steps 1, 2, 6, and 7 (the library's backlog issue
`demonstrate-a-client-application-generated-from-its-backlog`): each step prints one sentence of what it shows, then
its scenarios' checks; a part "Reports" prints the bank's four money flow reports, each with the rows its scenario read
through the gateway (`print-the-banks-money-flow-reports-in-the-demo`). It needs JDK 25 and Docker or podman, and builds the pinned gateway once when `~/.m2` lacks it:

```bash
semantic-graph-demo/demo.sh                 # every step, with the demo's whole build
semantic-graph-demo/demo.sh 6               # one step, or several: demo.sh 1 7
semantic-graph-demo/demo.sh reports         # the money flow reports and their rows
semantic-graph-demo/demo.sh --no-install 2  # with the library already installed
```

```bash
./mvnw install -DskipTests                              # the library, from the repository's root
./mvnw -f semantic-graph-demo/pom.xml verify            # the model, its tests, and the demo's trace
# through a real gateway (after scripts/build-pinned-gateway.sh and source scripts/testcontainers-env.sh):
./mvnw install -DskipTests -Psql-gateway-composer
./mvnw -f semantic-graph-demo/pom.xml verify -Psql-gateway-composer
```
