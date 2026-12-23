# Tell a Caller What to Do after an Error

`req~tell-a-caller-what-to-do-after-an-error~1`

A client application must learn from every error the library raises while it runs what to do next, without reading the error's text: retry the same call, find the aggregate again and apply the change to what is stored, fix the input, or fix the deployment. Only a read or a write sent under its idempotency key is retried; an unknown outcome, a conflict, and a database error the library does not know are found again; a build error carries no next step.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
