---
name: turn-a-request-into-backlog-changes
description: Translate text the user writes in their own words into concrete backlog changes - new issues, changed acceptance criteria, design, dependencies, or order, deferred or deleted issues - plus decisions (ADR or dated maintainer bullets) and open questions, in the project's own issue format. Step 1 of deliver-a-request; also use alone when the user describes what they want and asks to update the backlog.
---

# Turn a request into backlog changes

Every path, command, and convention comes from the project's **delivery profile** (`doc/delivery_profile.md`, written
by `set-up-the-delivery-pipeline`). A profile entry marked *not yet available* stops this step with that message and
the backlog issue that provides it; never guess a command or a path.

## Steps

1. **Split the text into statements.** Each sentence is one or more of: a behavior to add, a behavior to change, a
   behavior or element to remove, a constraint, a decision, a priority, or a question. Keep the user's words for each.
2. **Find what each statement touches:** search the backlog, `PLAN.md`, the requirements, the scenarios, the ADRs, and
   the open questions for its concepts (`rg` the nouns and verbs, then read the hits). Done work is in the completed
   changesets; a statement about it is a new issue, never an edit of history.
3. **Map each statement to a change:**

   | Statement | Backlog change |
   |---|---|
   | new behavior | a new issue (next number, or a decimal number to place it between two others) with goal, design, dependencies, acceptance criteria, tasks, trace targets, and a pending planning audit |
   | changed behavior | the issue's acceptance criteria, design, and trace targets; a requirement whose meaning changes gets a new trace ID version |
   | removal of a behavior | an issue that deprecates it now and an issue that removes it in a later version (rule 4 of `deliver-a-request`); never a removal in one step |
   | an issue no longer wanted | **deleted only with the user's explicit yes**; otherwise deferred with the reason |
   | constraint or decision | a dated bullet "(maintainer, <date>)" in the issue's design, and an ADR when it is general |
   | priority | `PLAN.md`'s "Next issues" line |
   | question | an open question with the issue that owns it |

4. **Show the change table** (statement -> change -> file) before writing. What the user said explicitly is applied as
   said; every interpretation, every deletion, and every reordering the user did not ask for waits for a yes.
5. **Write** the changes in the project's issue format, keep issue numbers and trace IDs stable, update "Next issues",
   and run the quick check and the trace of the profile.
6. **Hand over** to `specify-the-backlog-changes` the list of issues whose acceptance criteria changed.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
