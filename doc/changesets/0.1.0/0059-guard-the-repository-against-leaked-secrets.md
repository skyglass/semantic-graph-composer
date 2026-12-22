# GH-59 Guard the Repository against Leaked Secrets

**Milestone:** OS-2

## Goal

Stop a secret before it reaches git or GitHub, and keep the agent away from secret files: the guard rails of
[Deploy Safely](../user-guide/deploy-safely.md), sections 3.6 and 3.7 (maintainer, 2026-12-20).

## Design (proposed, to be confirmed with the maintainer)

* ADR-47 (`dsn~a-secret-is-stopped-before-git~1`): three gates, each catching what the one before misses.
* `.gitignore` for every secret-bearing path; a gitleaks pre-commit hook installed by a script that fetches a pinned
  gitleaks and verifies its checksum; a gitleaks step in `scripts/local-ci.sh` and the CI build that fails when
  gitleaks is missing, never skips (today `check-for-leaked-secrets.sh` skips it) (maintainer, 2026-12-22).
* Before the hook: one gitleaks run over the whole history; `.gitleaks.toml` allows the synthetic test passwords it
  finds, each path with its reason, so the hook stops only real secrets (maintainer, 2026-12-22).
* GitHub secret scanning with push protection, turned on by the maintainer: the gate a `git commit --no-verify` cannot
  pass, since the CI build runs only nightly; the agent confirms it read-only with `gh api` (maintainer, 2026-12-22).
* The agent proposes the Claude Code deny rules of section 3.7; the maintainer adds them to `.claude/settings.json`:
  the local deployment's secrets (`~/.local/state/semantic-graph/`), `~/.ssh/`, `~/.aws/`, and Terraform state
  (maintainer, 2026-12-22).
* **Security:** the whole issue.

## Dependencies

* `deploy-the-demo-and-its-gateways-through-a-safe-pipeline`

## Acceptance Criteria

* A commit with a canary secret is refused by the hook, and the CI step fails on it; the CI step fails when gitleaks is
  missing.
* The whole history passes gitleaks with `.gitleaks.toml`, whose every allowed finding names its reason.
* Push protection is on: `gh api` shows it enabled for the repository.
* The deny rules refuse reading `~/.local/state/semantic-graph/`, `~/.ssh/`, `~/.aws/`, and Terraform state in a
  Claude Code session.

## Tasks

- [x] History scan and `.gitleaks.toml`; hook and install script; local CI and CI steps; the proposed deny rules; the guide.
- [x] The deny rules of the guide's section 3.7 in `.claude/settings.json`, written by the agent and kept by the maintainer ("continue", 2026-12-22); a session shows them refusing.
- [x] ADR-47 stays `proposed`, as ADR-37 does: its evidence is shell scripts and workflows, which the trace does not read; `scripts/test-secret-guard.sh` is its test.

## Acceptance Evidence

| Criterion | Evidence | Status |
|---|---|---|
| A canary commit is refused by the hook; the CI step fails on it and when gitleaks is missing. | `scripts/test-secret-guard.sh` in a throwaway repository: the hook refuses a commit with a generated GitHub-token-shaped canary ("The commit holds a secret"); `check-for-secrets.sh` fails on the same secret committed with `--no-verify`; both refuse without gitleaks ("gitleaks is not installed"); no output shows the canary. It runs in `scripts/local-ci.sh` (step `secrets`, also for documents only) and in the CI build's job `secrets`. | Verified locally; CI after the merge |
| The whole history passes gitleaks with `.gitleaks.toml`, every allowed finding with its reason. | gitleaks 8.30.1 over the whole history: no finding, so `.gitleaks.toml` extends the default rules and allows nothing. | Verified |
| Push protection is on. | `gh api repos/skyglass/semantic-graph-composer --jq .security_and_analysis`: `secret_scanning` and `secret_scanning_push_protection` enabled. | Verified |
| The deny rules refuse reading the secret paths in a Claude Code session. | `.claude/settings.json` with the rules of section 3.7. In a session, reading a decoy file (no secret) in `~/.local/state/semantic-graph/` and a decoy `*.pem` was refused ("denied by your permission settings"), and a `printenv` was blocked; `~/.ssh/` and `~/.aws/` were not probed. `guarded-run -- env …` still runs, since `Bash(env)` denies only a bare `env`. | Verified |

## Trace Targets

* dsn~a-secret-is-stopped-before-git~1

## Planning Audit

Overall: PASS

Sources read: this changeset, ADR-25, the deploy guide's sections 3.6 and 3.7, `deployment/secrets.sh` and
`check-for-leaked-secrets.sh`, the CI workflows, the gap review of the pre-merge check of PR #58 (maintainer,
2026-12-22, "confirm all").

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | Each criterion has a check: the canary commit, the history scan, `gh api`, the deny rules. | |
| trace-targets-exist | REQUIRED | PASS | ADR-47 `dsn~a-secret-is-stopped-before-git~1` (proposed). | |
| dependencies-done | REQUIRED | PASS | GH-55 is merged. | |
| open-questions-resolved | REQUIRED | PASS | S1 to S5 confirmed. | |
| scope-stays-in-bounds | FLAG | PASS | No secret store, no AWS; the maintainer turns on push protection and adds the deny rules. | |
| failure-paths-tested | FLAG | PASS | `--no-verify`, a missing gitleaks, false positives. | |
| one-semantic-model-for-every-store | FLAG | PASS | Not touched. | |
| through-the-gateway | FLAG | PASS | Not touched. | |
