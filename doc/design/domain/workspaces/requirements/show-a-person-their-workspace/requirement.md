# Show a Person Their Workspace

`req~show-a-person-their-workspace~1`

A person who logs in to the studio's admin UI sees their own workspace, and only theirs: its schema, its namespace, the
gateway's URL, its database role, its client's ID and token endpoint, and its application's address; the first login
registers their account. The client's secret is never shown.

Status: proposed

Covers:
- `feat~workspaces~1`

Needs: scn
