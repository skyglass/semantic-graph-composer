# GH-27 Check Every Change Locally and Run CI Once a Day

**Milestone:** none (project infrastructure)

## Goal

Spend GitHub Actions minutes only on what was merged: every change is checked on the maintainer's machine before its
merge, and the workflows run once a day on `main` (maintainer, 2026-12-18, adopting the reference project's ADR-34).

## Design

* ADR-37 `dsn~local-checks-daily-ci~1`: `scripts/local-ci.sh` runs `clean install -Psql-gateway-composer` and the
  demo through the real gateway, stops at the first failure, and lists each step's warnings; `--affected` runs only
  the trace when nothing but documents or skills changed since `origin/main`. It runs under `guarded-run` when it is
  installed.
* `ci.yml` and `gateway-it.yml`: `schedule` and `workflow_dispatch` only; a first job skips a scheduled run when
  `main` is at the commit of the workflow's last successful run. `mutation.yml` stays weekly.
* No enable-and-disable workflows as in the reference project: a workflow without a pull-request or push trigger never
  runs on one.
* `main` has no branch protection with required checks, so no pull request waits for a check that no longer runs.
* **Security:** none; the skip job reads the workflow runs with `actions: read` and the job's own token.

## Dependencies

None.

## Acceptance Criteria

* A pull request and a push start no GitHub Actions run.
* `ci.yml` and `gateway-it.yml` run on `main` once a day and on demand, and a scheduled run on an unchanged `main`
  is skipped.
* `scripts/local-ci.sh` passes on a green branch, fails on the first red step with its log, and runs only the trace
  for a change of documents only with `--affected`.
* The developer guide, the delivery profile, ADR-32, and `merge-current-pr` name the new check.

## Tasks

- [x] ADR-37, proposed.
- [x] `scripts/local-ci.sh`.
- [x] Triggers and the skip job of `ci.yml` and `gateway-it.yml`.
- [x] Developer guide, delivery profile, ADR-32.
- [x] `merge-current-pr`: name what this project's `scripts/local-ci.sh --affected` runs.
- [x] Run `scripts/local-ci.sh` and `--affected` on this branch.
- [ ] Start both workflows by hand on `main` after the merge.

## Trace Targets

* dsn~local-checks-daily-ci~1

## Planning Audit

Overall: PASS

Sources read: the reference project's ADR-34, `scripts/local-ci.sh`, `daily-ci.yml`, `daily-ci-result.yml`; the
branch protection of `main` (none).

## Acceptance Evidence

| Criterion | Evidence | Result |
|---|---|---|
| A pull request and a push start no GitHub Actions run. | `ci.yml` and `gateway-it.yml` have only `schedule` and `workflow_dispatch`; `mutation.yml` only its weekly schedule; the push of this change to PR #28 started no run (only the empty start commit did, under the old triggers). | Verified |
| `ci.yml` and `gateway-it.yml` run on `main` once a day and on demand, and a scheduled run on an unchanged `main` is skipped. | The job `changed` of each compares `GITHUB_SHA` with the head commit of the workflow's last successful run on `main`; zizmor finds nothing. Its first scheduled run after the merge proves it on GitHub. | Pending the first daily run |
| `scripts/local-ci.sh` passes on a green branch, fails on the first red step with its log, and runs only the trace for a change of documents only with `--affected`. | Passed on this branch (library 427 s, demo 87 s, no warning); `--affected` ran everything because the branch changes code; the documents-only filter checked on sample file lists; shellcheck clean. | Verified |
| The developer guide, the delivery profile, ADR-32, and `merge-current-pr` name the new check. | This change. | Verified |
