# Deploy Safely

How to deploy a client application and the SQL Gateway Composer instances behind it to AWS, so that no secret ever
reaches git, GitHub, a command line, or an AI agent. The backlog issues that build it are
`deploy-the-demo-and-its-gateways-through-a-safe-pipeline` and
`deploy-from-github-actions-without-stored-cloud-credentials`; the decision is ADR-25.

The pipeline keeps the shape of the movie-stream workshop's deployment (Terraform for one EC2 host, Docker Compose,
versioned images, `start.sh infra|images|app|all`, `publish-and-redeploy.sh`, `destroy.sh` that keeps the data
volumes), and changes where the secrets live.

## 1. The rules

A secret is a password, token, private key, or anything that grants access. There are three places it can leak:

| Where | How it leaks | What prevents it |
|---|---|---|
| git and GitHub | a committed file, a workflow log, an Actions secret that is read by a compromised workflow | secrets are never in a file of the working tree; gitleaks before each commit and in CI; GitHub push protection; OIDC instead of stored credentials |
| the command line | shell history, `ps`, CI logs that echo commands | values are read hidden from the terminal or generated and piped; scripts never run with `set -x` |
| the AI agent | a file it reads, a command whose output it sees, something pasted into the chat | secrets never exist on the developer's machine; the agent has no AWS identity and runs no AWS command; Claude Code deny rules as a second line |

So: **secrets live only in AWS SSM Parameter Store** (`SecureString`, encrypted with KMS) **and in the memory of the
processes that use them.** People enter them; code, CI, and agents handle their **names** only.

## 2. What runs where

One EC2 host (Amazon Linux 2023) runs Docker Compose with the reference project's deployment view:

* Traefik on 80 and 443, with Let's Encrypt certificates;
* Keycloak and its PostgreSQL;
* Vault, auto-unsealed by AWS KMS, holding the gateway's database credentials;
* two SQL Gateway Composer instances;
* `pg-config`, `pg-reference`, `pg-replica` (PostgreSQL 18) on encrypted EBS volumes that Terraform attaches but never
  creates or deletes;
* the transaction log in an S3 bucket;
* two instances of the client application, which log in to the gateway with their users' OpenID tokens, so the client
  holds no database password at all.

## 3. One-time setup (a person, not the agent)

### 3.1 AWS identities

Use IAM Identity Center (single sign-on) and `aws sso login`; create **no access keys**. Make three permission sets:

| Profile | Who | Can | Cannot |
|---|---|---|---|
| `semantic-graph-admin` | the maintainer | Terraform, write parameters | — |
| `semantic-graph-deployer` | the maintainer's `start.sh images|app` and `publish-and-redeploy.sh` | push to ECR, `ssm:SendCommand` with the deployment document on the tagged host, `ssm:GetCommandInvocation`, `ec2:Describe*` | explicit **Deny** of `ssm:GetParameter*` on `arn:aws:ssm:*:*:parameter/semantic-graph/*` and of `kms:Decrypt` |
| host instance role | the EC2 host | `ssm:GetParameters` on `/semantic-graph/<environment>/*`, `kms:Decrypt` with that key, the transaction-log bucket, ECR pull, `AmazonSSMManagedInstanceCore` | anything else |

**The AI agent gets no AWS profile at all** (maintainer, 2026-12-20): it never runs an AWS command, and nothing it
starts can load AWS credentials. It writes and tests the scripts and Terraform offline and against the `local`
deployment with generated secrets; you run every command against AWS yourself. Deploy with `semantic-graph-deployer`,
which cannot show a secret either: AWS refuses it.

### 3.2 Terraform state

Create once an S3 bucket for the state (versioning on, encryption on, public access blocked) and use it as the backend
(`backend "s3" { bucket = "...", key = "semantic-graph/prod.tfstate", encrypt = true, use_lockfile = true }`). Pass no
secret as a Terraform variable, and mark outputs that are not public `sensitive = true`. The state then holds no
secret, and it is not on anyone's disk.

### 3.3 Infrastructure

```bash
AWS_PROFILE=semantic-graph-admin ./deployment/start.sh infra
```

It creates the VPC, the host with its instance role, a security group that opens **only 80 and 443** (no 22: the host
is reached by SSM, so there is no SSH key at all), the ECR repositories with immutable tags, the transaction-log
bucket, the KMS key, and attaches the data volumes you created beforehand, as in the workshop.

### 3.4 Secrets

Run this **in your own terminal, not through the agent and not with Claude Code's `!` prefix** (both put the terminal
into the conversation):

```bash
AWS_PROFILE=semantic-graph-admin ./deployment/set-secret.sh --generate pg-reference/password
AWS_PROFILE=semantic-graph-admin ./deployment/set-secret.sh keycloak/admin-password   # asks, input hidden
```

`set-secret.sh` reads the value with `read -rs` (or generates it with `openssl rand -base64 32`), pipes it to
`aws ssm put-parameter --type SecureString --overwrite --value file:///dev/stdin`, discards the command's output, and
prints only "stored /semantic-graph/prod/<name>". The value is never an argument, never in the shell history, never
on the screen. Prefer `--generate` for everything a person never types: database passwords, Keycloak's database
password, client secrets.

### 3.5 Vault

Open a shell on the host with `aws ssm start-session --target <instance-id>` and run `vault operator init` once. With
KMS auto-unseal there are no unseal keys, only recovery keys: put them into your password manager, never into a
file or the chat. Enable the AWS auth method for the host role, so the gateways log in to Vault with the instance
role and no Vault token is stored; write the gateway's database credentials; revoke the root token.

### 3.6 Repository guard rails

Three gates stop a secret on its way into the repository, each catching what the one before misses (ADR-47):

1. **The pre-commit hook** (`.githooks/pre-commit`) runs gitleaks over the staged changes. Install it once per clone
   with `scripts/install-git-hooks.sh`: it installs gitleaks at its pinned version, checks the archive's checksum,
   and sets `git config core.hooksPath .githooks`. Without gitleaks the hook refuses the commit instead of letting it
   through.
2. **The local CI and the CI build** run `scripts/check-for-secrets.sh` over the whole history and
   `scripts/test-secret-guard.sh`, which proves every gate refuses a canary secret. Both fail when gitleaks is
   missing; they never skip.
3. **GitHub's secret scanning with push protection** stops a push even when a commit skipped the hook with
   `--no-verify`. It is on for this repository; check it with
   `gh api repos/<owner>/<repository> --jq .security_and_analysis`.

`.gitignore` keeps out `.ssh/`, `**/.terraform/`, Terraform state and variables (only `*.tfvars.example` is
tracked), `*.pem`, `*.key`, `*.p12`, and `.env*` (only `.env.example`). A finding of gitleaks that is no secret is
allowed in `.gitleaks.toml` by its path or pattern, each with its reason.

### 3.7 AI-agent guard rails

The maintainer adds deny rules to `.claude/settings.json` (the agent proposes them; Claude Code asks before it changes
that file):

```json
{
  "permissions": {
    "deny": [
      "Read(~/.local/state/semantic-graph/**)", "Read(~/.ssh/**)", "Read(~/.aws/**)",
      "Read(./**/*.tfstate*)", "Read(./**/*.tfvars)",
      "Read(./**/*.pem)", "Read(./**/*.key)", "Read(./**/.env*)",
      "Bash(aws ssm get-parameter:*)", "Bash(aws ssm get-parameters:*)",
      "Bash(aws secretsmanager get-secret-value:*)", "Bash(vault read:*)", "Bash(vault kv get:*)",
      "Bash(printenv:*)", "Bash(env)", "Bash(docker compose config:*)", "Bash(terraform output -json:*)",
      "Bash(terraform show:*)", "Bash(./deployment/set-secret.sh:*)"
    ]
  }
}
```

Deny rules match command prefixes and a determined command can go around them, so they are the **second** line. The
first is that the developer's machine holds no secret and the agent has no AWS identity. Never paste a
secret into the chat; if it happens, rotate it (section 7).

## 4. Deploying a version

### 4.1 On this machine (target `local`)

The `local` target runs the whole deployment on Docker Compose (`deployment/compose.yml`): Traefik on
`localhost:8088` in front of two instances of Money Trail's service, one gateway instance (SQL Gateway Composer
supports several instances only later), its configuration database, the reference database with Apache AGE, and the
transaction log in SeaweedFS. It needs about 2.3 GiB of memory, so run it through `guarded-run`. Its secrets are generated on the first start into
`~/.local/state/semantic-graph/local/secrets`, readable by you only, and no script prints one; nothing here needs a
cloud account, so the agent runs it too.

```shell
deployment/start.sh local all                    # images, secrets, every service at the recorded releases (1 at first)
deployment/publish-and-redeploy.sh local 2       # one instance at a time, migrating through the gateway
deployment/rollout-test.sh local                 # from empty: write load, the gateway killed and restarted, the rollout, no loss, no leak
deployment/destroy.sh local                      # keeps the data and the secrets; --data removes them too
```

Open `http://localhost:8088/` in the browser to use Money Trail: open accounts, send transfers (shown as pending until
the gateway applied them, as booked then, or with the reason of a refusal), look up balances, and read the reports. The
banner names the release of the instance that answered, so it changes during `publish-and-redeploy.sh local 2`. The
page has no login yet, so the deployment publishes it on this machine only (`127.0.0.1`) until
`log-the-client-in-to-the-gateway-with-its-users-tokens` adds one; do not publish the port on another address.

While the one gateway is down or restarting, Money Trail refuses writes (a server error) and acknowledges none, so no
acknowledged write is lost; it answers again once the gateway is ready.

Money Trail at release 1 opens accounts; it books transfers and answers the reports from release 2 on, whose
transfers have a version and whose columns the reports read.

### 4.2 On AWS (target `aws`, the maintainer only)


```bash
AWS_PROFILE=semantic-graph-deployer ./deployment/publish-and-redeploy.sh 1.4.0   # in your own terminal
```

1. **images:** `./mvnw verify`, then the images are built and pushed to ECR with the tag `1.4.0` (immutable).
2. **app:** an SSM Run Command runs `deploy-on-host.sh 1.4.0` on the host. It prints only progress lines, because
   Run Command output can be read back by whoever sent it:
   1. fetches the parameters with the instance role, with `umask 077`, into `/run/semantic-graph/secrets/`, a root-only
      `tmpfs` that disappears on reboot;
   2. Docker Compose mounts each file as a secret; PostgreSQL reads `POSTGRES_PASSWORD_FILE`, the Spring Boot
      applications read `spring.config.import=configtree:/run/secrets/`, Keycloak gets its variables from a small
      entrypoint that reads the file;
   3. follows `roll-out-a-new-version-through-the-gateway`: the gateway ready
      (`/actuator/health/readiness`); one client instance starts and its Spring Boot Flyway migrates the schema
      through the gateway; the schema version is checked on `pg-reference` and `pg-replica` through the gateway; the other client instance rolls; the smoke scenarios run; the deployed model is recorded.
3. A gateway upgrade restarts the one gateway instance after its readiness drain; writes sent meanwhile are refused,
   never lost. Several instances, restarted one at a time, come with SQL Gateway Composer's support for them.

**Rollback** is `publish-and-redeploy.sh <previous version>`. It is safe for one version back: a version only removes
what the previous one no longer uses, the client accepts a database one version ahead, and Flyway ignores the newer
migration it does not know (its default `ignoreMigrationPatterns` is `*:future`).

**Admin consoles** (Keycloak's admin console, Vault's UI) are never routed publicly. Reach them with
`aws ssm start-session --target <instance-id> --document-name AWS-StartPortForwardingSession --parameters portNumber=<port>,localPortNumber=<port>`.

**Destroy** with `./deployment/destroy.sh`: it stops Compose, detaches and keeps the data volumes, and removes the
rest. The parameters stay until you delete them yourself.

## 5. From GitHub Actions

* `ci.yml` on every pull request: `./mvnw verify` and gitleaks.
* `release.yml` on a tag `v<version>`: `aws-actions/configure-aws-credentials` with an OIDC role whose trust policy
  accepts only `repo:<owner>/<repository>:environment:production`; the job pushes the images and sends the Run Command.
* The `production` environment requires the maintainer's approval. The agent neither starts nor approves it.
* The workflow has `permissions: { id-token: write, contents: read }`, pins every action by commit SHA, and stores
  **no secret**: the role ARN is a repository variable.

## 6. Checking that nothing leaked

Deploy once with recognizable generated values (canaries), then search for them: `gitleaks git` over the whole
history, the scripts' and Run Command output, the workflow logs, and the agent's transcript
(`~/.claude/projects/<project>/*.jsonl`). None may contain one.

## 7. Rotation and leaks

Rotate by running `set-secret.sh` again and `start.sh app` (the reference project plans rotation without a restart).
If a secret leaked anywhere: **rotate it first**, then clean up: rewrite the history with `git filter-repo` and ask
GitHub support to purge cached views, delete the affected agent transcript, and check CloudTrail for use of the old
value.

## 8. What changed against the workshop

| Workshop | Here | Why |
|---|---|---|
| secrets in `deployment/.env.prod` on the developer's machine, rendered into `.env` on the host | SSM Parameter Store, fetched on the host into a `tmpfs` | no secret file anywhere an agent or a backup can read |
| a GitHub token on the host to pull from GHCR | ECR through the instance role | no registry token exists |
| SSH with a key without a passphrase, port 22 open to one address | SSM Session Manager and Run Command | no key, no open port, every session audited |
| local Terraform state | encrypted S3 backend | the state is not on a laptop |
| pgAdmin and the Keycloak admin console public | SSM port forwarding | no public admin login |
| local scripts only | the same scripts, also from GitHub Actions with OIDC and an approval | no stored cloud credential |
