---
name: implement-the-specified-changes
description: Implement specified backlog changes red-first - remove the pending tag, write the scenario glue and see it fail, change the annotated model and the code until it passes, mark deprecated model elements with @Deprecated(since, forRemoval = true), and run the full build with its trace. Step 3 of deliver-a-request; also use alone for scenarios that are specified but not implemented.
---

# Implement the specified changes

Every path, command, and convention comes from the project's **delivery profile** (`doc/delivery_profile.md`, written
by `set-up-the-delivery-pipeline`). A profile entry marked *not yet available* stops this step with that message and
the backlog issue that provides it; never guess a command or a path.

In the semantic graph composer this step is `implement-issue` for each issue; in another project, the project's own
implementation skill if the profile names one, else these steps.

## Steps

1. **Audit** each issue's planning gates (criteria traced, trace targets exist, dependencies done, open questions
   resolved); a failing gate is reported, not worked around.
2. **Red:** remove the not-yet-implemented tag from the scenarios of the issue, write their glue, run them, and keep
   the failing output as evidence. A scenario that passes before the code changes proves nothing: fix the glue.
3. **Model in code:** change the annotated model as the specification says. A deprecated element gets
   `@Deprecated(since = "<version>", forRemoval = true)` and a Javadoc `@deprecated` that names its successor; its
   column and its mapping stay.
4. **Green:** write the smallest code that passes, with unit tests for its rules and its refusals, each error built the
   project's way (here `ErrorMessage`, `E-SGR-<module>-<n>`), and trace tags next to the smallest method.
5. **Fix the client's deprecations:** compile with removal warnings visible (`-Xlint:removal`); every use of an
   element deprecated in the *deployed* version is fixed now, because the next version may remove it and the build
   will fail then.
6. **Full build** of the profile, green, with the trace; record the acceptance evidence in each issue.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
