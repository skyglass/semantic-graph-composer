# Publish One Ontology Module per Bounded Context

`req~publish-one-ontology-module-per-bounded-context~1`

Each bounded context must publish an ontology module of its own, with its own IRI, importing only the modules and the standard vocabularies (Dublin Core terms, PROV-O, DCAT, SKOS) it reuses. A term that two contexts use with different meanings must be two concepts, each narrower than a shared concept by `skos:broader`, never subclasses of one enterprise-wide class.

Status: proposed

Covers:
- `feat~semantic-model~1`

Needs: scn
