---
name: generate-the-schema-migration
description: Generate the next Flyway migration from the difference between the deployed domain model and the new one - only the difference, classified compatible, deprecating, or breaking, refusing removals of elements that were not deprecated or that the deployed client still uses - and verify it on an empty database and on one at the deployed version. Step 4 of deliver-a-request; also use alone whenever the model changed.
---

# Generate the schema migration

Every path, command, and convention comes from the project's **delivery profile** (`doc/delivery_profile.md`, written
by `set-up-the-delivery-pipeline`). A profile entry marked *not yet available* stops this step with that message and
the backlog issue that provides it; never guess a command or a path.

The migration is a script only. The client application's Spring Boot Flyway applies it at startup through its data
source, which names SQL Gateway Composer, so the DDL is in the gateway's transaction log and reaches every database
behind it (maintainer, 2026-12-16).

## Steps

1. **Generator first.** If the profile names a generator (in the semantic graph composer, the build once
   `generate-the-migration-from-the-change-of-the-semantic-model` is done), run it and go to step 4.
2. **Otherwise compare by hand** the deployed model (the profile's deployed model record) with the new one, element by
   element: concepts -> tables, attributes -> columns with their types and nullability, relationships -> foreign keys
   or link tables, identities -> primary keys, rules -> constraints.
3. **Write the difference** as `V<version>__<change>.sql` in the profile's location, in its dialect:
   * **compatible:** `CREATE TABLE`, `ADD COLUMN` (nullable, or with a default), new indexes and foreign keys;
   * **deprecating:** nothing is dropped. A deprecated column gets `COMMENT ON COLUMN ... IS 'deprecated since <v>, use
     <successor>'`. A rename or a type change adds the successor, copies the data, and keeps both in step with a
     trigger, because clients of the previous version keep writing the old column during the rollout;
   * **breaking:** drops only deprecated elements and their triggers.
4. **Refuse** and stop, with the element and the fix, when the change removes, renames, or retypes an element that
   the deployed model did not deprecate, or that the deployed client still uses.
5. **Verify** the script with Flyway against an empty database (all migrations) and against a database at the deployed
   version (only the new one), the way the project's integration tests reach a database: through a gateway when the
   tests have one, else on PostgreSQL directly. A failed check is fixed in the script, never in Flyway's history.
6. **Report** the file, its classification, and the verification output.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
