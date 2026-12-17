# Persist Aggregates through the Gateway

`req~persist-aggregates-through-the-gateway~1`

A client application must save, find, and delete its annotated aggregates through SQL Gateway Composer without an ORM, with statements the SQL module of its database generates from the semantic model: its attributes, its references, and the link tables of its relationships to many. A save of an aggregate with synchronous writes changes it only at the version the application loaded and refuses it when another instance changed it since; a transaction that saves an aggregate with asynchronous writes and one without is refused before a statement is sent. A read after a synchronous save sees the saved aggregate, and after an asynchronous one once the gateway applied it.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
