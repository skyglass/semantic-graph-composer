# Persist Aggregates through the Gateway with Hibernate

`req~persist-aggregates-through-the-gateway-with-hibernate~1`

A client application must persist its annotated aggregates with Hibernate through SQL Gateway Composer: with an sgc-jdbc URL, Hibernate must speak the dialect of the database behind the gateway without further settings, and every write of an aggregate annotated with asynchronous writes must reach the gateway as an asynchronous write, while the writes of other aggregates stay synchronous; a setting the application gives itself always wins. Hibernate must accept the gateway's answer to an asynchronous write, which has no row count, and still check the row count of every other write; it must refuse at startup an aggregate with asynchronous writes and a version attribute, and refuse a transaction that writes an aggregate with asynchronous writes and one without, before the conflicting statement is sent.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
