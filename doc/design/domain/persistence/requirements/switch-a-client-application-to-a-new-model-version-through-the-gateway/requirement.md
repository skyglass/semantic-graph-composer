# Switch a Client Application to a New Model Version through the Gateway

`req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1`

A client application must switch to any new release of its semantic model through SQL Gateway Composer without a pause and without losing or doubling a write: the new client's Flyway applies its migration at startup while clients of the previous release keep writing. This holds for every release, breaking ones included, because a release removes only elements that the previous deployed release no longer uses, and that release's statements no longer name them (fixing the deprecations is the client's responsibility, and the build fails otherwise). A client starts against a database of its own release or the next one, and refuses one two or more releases ahead.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
