# Research a Linked Data Knowledge Graph through the Gateway as Training Data for Hosted Language Models

**Milestone:** OS-5

**Kind:** research (maintainer, 2026-12-19). The result is a report, a probe, a proposed ADR, and proposed backlog
changes for the maintainer to confirm, not product code.

## Goal

Build a global Linked Data set as a semantic knowledge graph in a database behind SQL Gateway Composer, and use its
very large data to train or ground language models hosted on the maintainer's own compute, for example EC2 instances
of AWS (maintainer, 2026-12-19). Linked Data is a global, distributed database: things identified by IRIs, described
with shared vocabularies, linked across independently built sources, and served over HTTP with RDF/RDFS and SPARQL,
usually without OWL because its graphs are very large. Sources such as Wikidata, GeoNames, and DBpedia are widely used
to train or enrich language models, because they combine text with machine-readable metadata about it.

## Sources to evaluate

* **Wikidata** (`https://query.wikidata.org/`): the collaboratively maintained knowledge graph of nearly any topic.
* **GeoNames** (`http://sws.geonames.org/`): millions of places, linked to countries, regions, and population.
* **US Census Data** (`https://data.census.gov/`): population, demographics, and economics.
* **Project Gutenberg** (`https://www.gutenberg.org/`): the catalogue of public-domain literary works.
* **FOAF**: the vocabulary of people and their relationships.
* **MusicBrainz** (`https://musicbrainz.org/`): artists, albums, and recordings.
* **DBpedia** (`https://www.dbpedia.org/`): structured data from Wikipedia infoboxes, being replaced by Wikidata; only
  for comparison.

## Research questions

1. **Import into one semantic model.** How the RDF/RDFS data of each source maps into the library's semantic model
   (`constr~one-semantic-model-for-every-store~1`), which is OWL-based: which vocabulary becomes concepts,
   relationships, and attributes; how an entity keeps its IRI and its links to other sources (`owl:sameAs`, external
   identifiers); what the model cannot express, reported per kind as a loss report rather than lost silently.
2. **Scale through the gateway.** Wikidata alone holds billions of statements. Can buffered asynchronous writes, Raft,
   and the S3 transaction log load and keep such a graph (`constr~sql-gateway-composer-as-the-database~1`)? Measure
   load throughput, log and storage size, and query latency against the quality goals of OS-3
   (`measure-graph-queries-against-the-quality-goals`); compare a full dump with domain slices, and plan incremental
   updates from each source's change feeds.
3. **Querying.** Compare SPARQL against the sources with the library's semantic queries in the openCypher and
   SPARQL subsets answered by each plugin's SQL (ADR-42, ADR-57; P5, maintainer, 2026-12-27, "confirm all"), and decide whether the library should offer a SPARQL endpoint, or only federated reads
   of the sources' own endpoints.
4. **Training or grounding.** Training a model from scratch is out of reach of this project; compare instead:
   * fine-tuning an open-weight model hosted on EC2 (for example with low-rank adapters) on texts generated from graph
     facts;
   * graph-grounded retrieval at question time, which needs no training (`answer-with-graph-facts-and-their-provenance`);
   * both together.

   Hosted provider models such as Claude cannot be trained on this data; they stay the question translator of
   `ask-the-semantic-graph-in-natural-language`. Define how graph facts become training and evaluation sets, each
   example carrying the IRIs and the source of its facts.
5. **Licences.** Decide per source what may be stored, published, and used for training, and the attribution it needs:
   Wikidata is CC0, GeoNames CC BY, DBpedia CC BY-SA, MusicBrainz's core data CC0 but parts non-commercial, Project
   Gutenberg's site forbids automated crawling (use its catalogue dumps), and US Census data is public. A source whose
   terms do not allow a use is left out of it.
6. **Cost and operations on AWS.** EC2 instance types (accelerated ones for training and inference), storage for the
   dumps and the transaction log, and the estimated cost of the probe and of a full load.

## Deliverables

* A report `doc/research/linked-data-knowledge-graph-as-training-data.md`: the answers, marking what is measured,
  cited, and assumed.
* A probe: a GeoNames slice and a Wikidata slice loaded through a real gateway into the semantic model and the
  property graph, queried across both sources, and exported as a small training and evaluation set with provenance.
* A proposed ADR on importing Linked Data into the semantic model, and proposed backlog changes, for the maintainer to
  confirm.

## Design notes

* **AWS (maintainer's rule):** no agent runs anything on AWS, and no agent locates, reads, or uses AWS credentials or
  their configuration. The agent prepares the scripts and infrastructure definitions and tests them offline with
  synthetic credentials and stubs; the maintainer runs every step on AWS. Deployment follows
  `deploy-from-github-actions-without-stored-cloud-credentials`.
* **Privacy:** the probe uses only public data; no personal data of the maintainer or of clients leaves the machine.

## Dependencies

* `create-the-property-graph-through-the-gateway`
* `measure-graph-queries-against-the-quality-goals`
* `ask-the-semantic-graph-in-natural-language`

## Acceptance Criteria

* The report answers the six research questions with sources, and marks what is measured, what is cited, and what is
  assumed.
* The probe runs through a real gateway, and its measurements are recorded in the report.
* Every source used in the probe has its licence decision recorded.
* The maintainer has decided on the proposed ADR and backlog changes.

## Tasks

- [ ] Read the sources' documentation and licences; write the mapping into the semantic model.
- [ ] Build and run the probe; measure the load and the queries; record them.
- [ ] Prepare the EC2 scripts for fine-tuning; the maintainer runs them; record the result.
- [ ] Propose the ADR and the backlog changes; apply what the maintainer confirms.

## Trace Targets

* none until the maintainer confirms the proposed ADR

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| one-semantic-model-for-every-store | FLAG | PENDING | | |
| through-the-gateway | FLAG | PENDING | | |
