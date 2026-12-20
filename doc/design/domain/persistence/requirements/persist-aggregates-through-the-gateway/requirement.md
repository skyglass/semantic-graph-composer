# Persist Aggregates through the Gateway

`req~persist-aggregates-through-the-gateway~1`

A client application must save, find, and delete its annotated aggregates through SQL Gateway Composer without an ORM, with statements the SQL module of its database generates from the semantic model: its attributes, its references, and the link tables of its relationships to many. A save of an aggregate with synchronous writes changes it only at the version the application loaded and refuses it when another instance changed it since; a save of an aggregate with asynchronous writes that another instance changed since is refused when the gateway applies it, none of its transaction's writes take effect, and the application reads the refusal from the outcome of its transaction's idempotency key and saves again after finding the aggregate again; a transaction that saves an aggregate with asynchronous writes and one without is refused before a statement is sent. A read after a synchronous save sees the saved aggregate, and after an asynchronous one once the gateway applied it. A delete of an aggregate with asynchronous writes and a version keeps it as a tombstone, which no read finds as what it asks for and which refuses every later save of it and every new aggregate with its identity. An append-only aggregate is only inserted, once: a second save of its identity and every delete are refused, and the database itself refuses every update or delete of its rows, also by SQL that bypasses the library.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
