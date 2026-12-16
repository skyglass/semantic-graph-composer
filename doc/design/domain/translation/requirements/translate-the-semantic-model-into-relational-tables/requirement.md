# Translate the Semantic Model into Relational Tables

`req~translate-the-semantic-model-into-relational-tables~1`

The semantic model must translate into the DDL of a relational schema in the dialect of the database behind the gateway: a table per aggregate and entity keyed by its identity, a column per attribute, a reference column or a link table per relationship, and a JSON column per value object, with references between aggregates by identity only and statements that can run again without effect.

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
