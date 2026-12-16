# Quality Requirements

The quality goals are drawn from the book and the reference project's load profiles, and stated with measurable
scenarios when the first chapters are reviewed. Until then:

* **Correctness first.** Every generated statement is proven by a scenario or a test; every refusal names what to
  change (ADR-15).
* **No hidden cost.** The library adds no round trip to a statement: the semantic model is read once at startup, the
  markers are string prefixes, and translations are pure functions of the model and the query.
