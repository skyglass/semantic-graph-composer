# Resolved Issues

| ID | Decision | Where |
|---|---|---|
| RI-2 | OI-8: the workspace studio's code lives in new modules of this repository, so it shares one trace and uses the library as its own first product (maintainer, 2026-12-16). | `provision-a-workspace-for-every-registered-account`, ADR-1 |
| RI-3 | OI-9: every push to a workspace's default branch that passes the standard checks deploys; release tags are not required (maintainer, 2026-12-16). | `connect-a-github-repository-to-a-workspace`, blueprint section 8 |
| RI-4 | OI-11: the first cluster is k3s on one EC2 host, deployed by the safe pipeline; a managed cluster follows when one host is not enough (maintainer, 2026-12-16). | ADR-26 |
| RI-1 | Annotation processor options cannot contain hyphens; the options are `semanticgraph.namespace` and `semanticgraph.prefix`. | `SemanticModelProcessor` |

## Handed over to backlog issues

None yet.
