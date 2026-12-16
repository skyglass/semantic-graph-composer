---
name: roll-out-a-new-version-through-the-gateway
description: Roll a new version of a client application out through every SQL Gateway Composer instance - check the gateways are ready, start one client instance so its Spring Boot Flyway migrates the schema through the gateway, wait until every database behind every gateway instance has the new version, roll the other client instances while the previous version keeps writing, run the smoke scenarios, and record the deployed model. Step 5 of deliver-a-request; run only after the user confirms the deployment.
---

# Roll out a new version through the gateway

Every path, command, and convention comes from the project's **delivery profile** (`doc/delivery_profile.md`, written
by `set-up-the-delivery-pipeline`). A profile entry marked *not yet available* stops this step with that message and
the backlog issue that provides it; never guess a command or a path.

**Ask before the first deployment command, every time:** name the client application, the version, its model
classification, the migration, and the environment.

Every version rolls out the same way, without a pause (ADR-24): the previous version keeps writing, and its writes stay
valid because the new version removes only what the deployed version no longer uses.

## Steps

1. **Preconditions:** the full build is green; the migration was verified; the model classification is known; for a
   breaking version, the deployed record shows no use of the removed elements.
2. **Gateways ready:** every gateway instance answers its readiness URL. A gateway instance that is not ready stops the
   rollout.
3. **First instance migrates:** deploy one client instance. Its Flyway applies the script through the gateway at
   startup; read its log for the applied version. A failed migration stops the rollout; on PostgreSQL the failed
   script is rolled back, and the previous version keeps running untouched.
4. **Every database has it:** through each gateway instance (and on each replica the profile lists), run the schema
   version query until it shows the new version, with the profile's timeout for replication. A database that stays
   behind stops the rollout and is reported with its lag.
5. **The rest:** deploy the other client instances one by one, each ready before the next.
6. **Smoke:** run the profile's smoke scenarios through the gateway.
7. **Record** the deployed version and the deprecated elements its code still uses in the profile's deployed model
   record, so the next build can refuse a removal they still need. Commit it only when the user asks.
8. **Gateway upgrades** are a different rollout: when the gateway instances themselves change version, restart them
   one at a time and let each finish its readiness drain before the next (the reference project's GH-33).

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
