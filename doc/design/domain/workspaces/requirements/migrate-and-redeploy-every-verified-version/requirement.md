# Migrate and Redeploy Every Verified Version

`req~migrate-and-redeploy-every-verified-version~1`

Every verified version must be rolled out to the workspace's namespace without a pause: the first new container applies its Flyway migration to the workspace's schema through SQL Gateway Composer at startup, and the other containers follow, while the previous version keeps serving until the new one is ready.

Status: proposed

Covers:
- `feat~workspaces~1`

Needs: scn
