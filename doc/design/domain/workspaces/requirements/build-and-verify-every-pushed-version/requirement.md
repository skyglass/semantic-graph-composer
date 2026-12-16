# Build and Verify Every Pushed Version

`req~build-and-verify-every-pushed-version~1`

Every push to the connected repository's default branch must be built in an isolated build of its own and pass the standard checks of a canonical specification (unit and acceptance tests, architecture rules, the OpenFastTrace trace, coverage, vulnerability and secret scans, the specification format, and the safe model change rules) before it becomes a version that can be deployed.

Status: proposed

Covers:
- `feat~workspaces~1`

Needs: scn
