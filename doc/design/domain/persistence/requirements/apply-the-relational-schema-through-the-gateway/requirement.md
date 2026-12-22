# Apply the Relational Schema through the Gateway

`req~apply-the-relational-schema-through-the-gateway~1`

A client application must get the relational schema of its semantic model as a Flyway migration that the build generates with the SQL module of its database, never with an ORM, and that the application applies through its data source, so through SQL Gateway Composer: on an empty schema the migration creates every table, and on a schema that has it, applying it again changes nothing. The generated migrations keep a history table of their own and run after the application's own migrations. A native analytical query of the application must name only tables and columns of the semantic model and bind every value as a parameter: the build refuses any other query, naming the query, its line, and the table, column, or value, and the application runs the checked query through the gateway. The migration also creates the version guard of every aggregate with asynchronous writes and a version, so the application's start only checks that the guard is there and needs no right to create functions or triggers.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
