# Build the Fact Tracing Product on the Semantic Graph

**Milestone:** after OS-2

## Goal

The full version of demo 4, Fact Tracing (maintainer, 2026-12-18): a product, a client application of the library, that
traces every fact of a news network of millions of articles to its original facts, per category and with weights; seals
every fact in a hierarchy of tamper-evident ledgers so that no fact can be changed once written; weighs each fact's
trustworthiness by independent audit processes; and registers its auditors and publishers in a decentralized identity
system built on the same fact tracing. Facts have units of measure and operations with other facts. This issue holds the
product vision and its theory; it is split into slices before any of it is implemented, and
`demonstrate-fact-tracing-with-a-tamper-evident-ledger` is its first, short slice.

## Design (proposed, to be confirmed with the maintainer)

### The theory of fact tracing

1. **Statements.** A statement is one claim in canonical form: a subject and a predicate named by the ontology, an
   object or a quantity (magnitude, unit, uncertainty interval), a validity time (a UTC interval), and its category.
   The quantity is stored converted to the coherent unit of its dimension, so equal claims written in different units
   are equal. A statement's identity is the hash of its canonical form (content addressing): the same statement in two
   facts is one statement, which makes "contains" exact for structured statements.
2. **Facts.** A fact is an ordered chain of statements and the facts it cites, recorded by a publisher at a moment and
   signed with the publisher's key. Every statement and every citation carries a **category** from the ontology's
   taxonomy (quantity, identity, time and place, cause, attribution, forecast, definition, derivation; extendable) and
   a **weight** in (0, 1], the share of the fact that rests on it; the weights of one fact sum to 1 (**conservation**).
   A statement that is essential to the fact (it is false if the statement is) is marked so.
3. **Containment and origins.** A fact rests on the facts it cites, transitively. The **original fact** of a statement
   is the earliest sealed fact that introduces it without citing a fact that contains it. Tracing a fact F gives, for
   each category, its original facts and the weight that flows to each: the product of the weights along a path of
   citations, summed over all paths. By conservation, the weights of F's origins sum to 1: tracing is a distribution
   of the fact over its origins ("where does the weight of this fact come from"), computable as the absorption
   probabilities of a Markov chain on the citation graph. A cycle of citations is reported and broken at its latest
   fact.
4. **Time: basic, past, and future facts.** A basic fact holds at every time (a definition, a unit conversion, a
   constant) and is superseded only by a new version of itself. A past fact was observed in its validity interval. A
   future fact forecasts or promises a value for a later interval and names its resolution time; when that time comes,
   a past fact of the same subject and predicate **resolves** it, confirmed when their uncertainty intervals overlap,
   refuted otherwise, and the resolution is a fact too.
5. **Units and the algebra of facts.** A unit is a scale (and an offset, for temperatures) of a dimension, a vector of
   exponents over the base quantities (length, mass, time, current, temperature, amount, luminosity) and the countable
   bases (item, bit, and one base per currency). Unit definitions are basic facts, so every conversion is traceable.
   Operations on facts give **derived facts**: sum and difference of one dimension, product and quotient adding and
   subtracting dimensions, conversion, aggregation over a time series, and comparison. A derived fact cites its
   operands with weights from their relative sensitivity (the absolute elasticity of the result to each operand,
   normalized to 1), its uncertainty propagates by interval arithmetic, and its validity time is the intersection (for
   a combination) or union (for an aggregation) of the operands'. A sum of two dimensions, a sum of two currencies
   without a dated rate fact, or a comparison of disjoint times is refused with its error message. Two facts of the same
   subject, predicate, and overlapping validity whose uncertainty intervals are disjoint **contradict** each other; the
   contradiction is recorded as a fact citing both.
6. **Trust.** A statement's trust is the mean of a Beta distribution over the verdicts of independent audits: each
   confirmation adds the auditor's reputation to its successes, each refutation to its failures, starting from one of
   each; "unverifiable" adds nothing. A fact's trust is the weighted mean of its statements' trust over its origin
   distribution, capped by the lowest trust of its essential statements. An audit of an origin changes the trust of
   every fact resting on it, recomputed along the citations from the audit's event. Auditors connected in the identity
   graph within a distance, or by one organization, form one **cluster** and count once (against sock puppets). An
   auditor's **reputation** is its calibration: one minus its mean Brier score over the statements it audited that were
   later resolved or decided by a large independent majority. A publisher's track record is the trust of its facts.
7. **The ledger.** A fact's checksum covers its canonical form, its statements' identities, and the checksums of the
   facts it cites (a Merkle graph): changing any fact changes the checksum of every fact resting on it. A block holds
   facts, the Merkle root of their checksums, the previous block's checksum, a time, and the signer. Ledgers form a
   **hierarchy**: every publisher, auditor, and the identity registry write their own chain, and a network chain anchors
   their heads at an interval; independent nodes co-sign each head as witnesses, so a rewritten chain disagrees with the
   heads others signed. Nothing is updated or deleted: a correction or retraction is a new fact naming the one it
   corrects. The application's login may only insert and read; the gateway's transaction log on S3-compatible storage
   is a second copy. No mining and no coin: consensus is the gateway's Raft inside one operator and the witnesses'
   signatures between operators.
8. **Forgetting in an append-only ledger.** Personal data in a statement is stored encrypted with a key per person, and
   the checksum covers the ciphertext; forgetting the person deletes the key (`forget-a-person-in-an-append-only-history`),
   and every chain still verifies.
9. **Identity.** An identity is a fact "this key speaks for this subject", signed by the key and attested by other
   identities with weights; a publisher or an auditor is registered by attestations from registered identities of
   distinct clusters; key rotation and revocation are facts. Every fact and audit is signed and verified at write and in
   every audit, by any node from the ledgers alone, with no central registry. An identity's trust is computed like a
   fact's.

### The news system

* An **article** is a fact whose headline and body claims are statements, citing the articles and facts it rests on;
  an **outlet** is a publisher with its own chain.
* A **simulation** generates a world of basic, past, and future facts with known truth, and outlets that report
  originally, copy, paraphrase, distort a quantity by a factor, fabricate, or forecast, writing millions of articles,
  and auditors of known accuracy, some of them colluding.
* **Measures:** the share of planted origins found (precision and recall); how well trust separates true from false
  facts (area under the curve); the time to trace a fact at depth 10 and at depth 30; articles written per second
  through the gateway; every tampering found.
* Statements are structured; extracting them from an article's text is a later slice with its own trust
  (`ask-the-semantic-graph-in-natural-language`).

### What it needs from the library

Transitive queries (`follow-transitive-relationships-with-recursive-sql`), relationships with their own facts
(`translate-relationships-that-carry-their-own-facts`), domain events (done), provenance in named graphs
(`separate-schema-instances-and-provenance-into-named-graphs`), shapes
(`validate-instance-data-with-shapes-from-the-ontology`), history and as-of trust
(`query-current-state-and-history-in-the-analytical-database`, `replay-from-event-sourcing-checkpoints`), forgetting
(`forget-a-person-in-an-append-only-history`), and the quality goals at millions of facts
(`measure-graph-queries-against-the-quality-goals`). A gap it finds in the library, such as aggregates that may only
be inserted, becomes a library backlog issue, never a workaround in the product.

* **Security:** keys are generated per identity and never leave their owner; made-up data only in tests and
  simulations; an article about a real person is out of scope until a legal review.

## Dependencies

* `demonstrate-fact-tracing-with-a-tamper-evident-ledger`
* `separate-schema-instances-and-provenance-into-named-graphs`
* `validate-instance-data-with-shapes-from-the-ontology`
* `query-current-state-and-history-in-the-analytical-database`
* `forget-a-person-in-an-append-only-history`
* `measure-graph-queries-against-the-quality-goals`

## Demo Slice (the driving example)

The full version of demo 4, Fact Tracing: a news network of millions of generated articles from hundreds of outlets,
audited by independent auditors, every fact traced to its origins with its trust.

## Acceptance Criteria

* The theory above is written as the product's own specification, with a scenario per rule (conservation, origins,
  resolution, units, contradiction, trust, clusters, reputation, ledger, identity), before the first slice starts.
* Tracing finds at least 99% of the planted origins of a simulation of one million articles, with no origin that was
  not planted.
* Trust separates true from false facts of the simulation with an area under the curve of at least 0.9, also with 10%
  colluding auditors.
* Every change of a stored fact, statement, block, or identity is found by the ledgers' check and by the witnesses'
  heads.
* Tracing a fact at depth 10 answers in under 1 second and at depth 30 in under 5 seconds on the simulation, measured
  by `measure-graph-queries-against-the-quality-goals`.
* Forgetting a person leaves every chain verifiable and no readable personal data.
* Every statement goes through the gateway, and the product uses only the library's public API.

## Tasks

- [ ] Split this issue into slices (Split Points) with the maintainer, each with its own acceptance criteria.
- [ ] Write the product's specification of the theory with its scenarios.

## Split Points

1. The ledger, its hierarchy, and its check.
2. Statements, units, and the algebra of facts.
3. Tracing, weights, and contradictions.
4. Identity and attestations.
5. Audits, trust, clusters, and reputation.
6. The news system and its simulation at a million articles.
7. Extracting statements from an article's text.
8. Witnesses and nodes of several operators.

## Trace Targets

* req~follow-transitive-relationships-with-recursive-sql~1
* req~translate-relationships-that-carry-their-own-facts~1
* req~separate-schema-instances-and-provenance-into-named-graphs~1
* req~validate-instance-data-with-shapes-from-the-ontology~1
* req~query-current-state-and-history-in-the-analytical-database~1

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
