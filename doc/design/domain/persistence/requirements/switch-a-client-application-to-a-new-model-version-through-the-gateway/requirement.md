# Switch a Client Application to a New Model Version through the Gateway

`req~switch-a-client-application-to-a-new-model-version-through-the-gateway~1`

A client application must switch to any new version of its semantic model through SQL Gateway Composer without a pause and without losing or doubling a write: the new client's Flyway applies its migration at startup while clients of the previous version keep writing. This holds for every version, breaking ones included, because a version removes only elements that the previous deployed version no longer uses (fixing the deprecations is the client's responsibility, and the build fails otherwise).

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
