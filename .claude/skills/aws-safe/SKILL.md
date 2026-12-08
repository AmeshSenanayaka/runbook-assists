---
name: aws-safe
description: Do AWS work through the AWS CLI safely and visibly — environment and target checks, re-runnable step scripts, approval before every change, verification after every write, ordered cleanup. Use for any AWS task, including deploying a container to ECS Fargate.
---

# /aws-safe

## 0. Shell and target check (ALWAYS first — most failures in practice came from here)
- Detect the shell and stick to it for the whole task: `PS ...>` = PowerShell, `MINGW64 ... $` = Git Bash, `user@host:~$` = WSL/Linux.
  Generate commands for THAT shell only. Prefer bash (WSL, else Git Bash). Never mix PowerShell and bash syntax.
- Git Bash + Windows `aws.exe`: `export MSYS_NO_PATHCONV=1` (otherwise `/ca/x`, `/ecs/x` are rewritten to Windows paths
  → "must be a fully qualified name"); write JSON files inside the project and use RELATIVE `file://infra/x.json`
  (`/tmp/...` paths from `mktemp` are invisible to aws.exe). Paste with Shift+Insert, not Ctrl+V.
- Always: `set -u` (an empty variable becomes an error instead of a silent `""`), `export AWS_PAGER=""`.
- Run and SHOW these read-only checks, then confirm with the human:
  `aws --version`, `aws sts get-caller-identity` (account; refuse if the ARN ends in `:root`), `aws configure list` (profile, region).
- Real AWS vs emulator: check `AWS_ENDPOINT_URL`. Emulator → account `000000000000`. Real AWS → `unset AWS_ENDPOINT_URL AWS_SHARED_CREDENTIALS_FILE AWS_CONFIG_FILE AWS_CA_BUNDLE`.
  Ask the interviewer which one to use; never bring a personal account into a screen share without asking.
- Region: pin it explicitly (`export AWS_REGION=... AWS_DEFAULT_REGION=...`, `aws configure set region ...`).
  Tell the human to switch the CONSOLE to the same region — resources "missing" in the console are usually in another region.
- Emulator gaps: control-plane APIs are reliable; data-plane behaviour (S3→SQS event delivery, ECR docker push) may not work.
  Smoke-test those first. A `NotImplemented`/501 is the emulator's limit — note it and move on, don't debug it.

## 1. Plan
List the resources in dependency order with names (`<app>-...`), tag them (e.g. `task=<tag>`), and say which cost money.
Check for name collisions with other stacks: cleanup scripts must not delete a resource another stack depends on
(e.g. a shared ECR repo).

## 2. Script, re-runnable, step-by-step
- `infra/deploy.sh <step>|all` + `infra/cleanup.sh`. Variables at the top; `set -euo pipefail`.
- Each step get-or-create (describe first; create only if missing) so it is safe to re-run after a failure.
- Persist values between steps/terminals in a file (`infra/vars.sh` or `infra/.state/`), never rely on shell history.
  Print every derived value (`echo "QARN=$QARN"`) and stop if any is empty or `None`.
- Derive endpoints from the API, never build them by hand
  (e.g. ECR registry = `repositoryUri` from `describe-repositories`, not `<acct>.dkr.ecr...`).
- Secrets: read into a variable without echoing (`read -rsp` or from `.env`), store as SSM SecureString,
  reference via ARN. Print only the length.
- For ECS Fargate deploys, start from `templates/deploy-ecs.sh` and `templates/cleanup-ecs.sh` (rehearsed, re-runnable)
  and adapt them, saying so: "this is my standard deploy template".

## 3. Approval
Before ANY create/update/delete/put/attach/IAM command: show it, explain it in one line, wait for approval.
Run ONE step at a time, read the output, then continue — never paste all steps at once (a failed early step makes every
later step fail confusingly). Read-only commands (describe, list, get, receive with wait) can run freely.

## 4. Verify every write
Commands like `put-role-policy`, `put-bucket-notification-configuration` and `attach-role-policy` print NOTHING on success,
so silence is not proof. After each write, read it back (`get-role-policy`, `get-bucket-notification-configuration`, ...)
and check the real ARNs are there. Use `aws ... wait` where one exists (`services-stable`, `table-exists`, `function-active-v2`).

## 5. Least privilege
Scoped inline policies on exact ARNs (queue ARN, `bucket/incoming/*`, one SSM parameter). No `*`, no AdministratorAccess,
no root. For S3→SQS: a queue policy allowing `s3.amazonaws.com` `sqs:SendMessage` with `aws:SourceArn` (+ `aws:SourceAccount`).

## 6. Errors — read them literally
| Symptom | Cause |
|---|---|
| `expected one argument` / `s3:///...` / `Invalid bucket name ""` | variable empty (new terminal, wrong shell) |
| `Unable to load paramfile file:///tmp/...` | Git Bash path vs Windows aws.exe — use relative paths |
| `must be a fully qualified name` | Git Bash path rewriting — `MSYS_NO_PATHCONV=1` |
| `'export'/'unset' is not recognized` | bash commands in PowerShell |
| `Unable to validate destination configurations` | missing SQS queue policy for S3 |
| `CannotPullContainerError` | no public IP / no route, wrong image tag |
| `ResourceInitializationError ... ssm` | execution role can't read the parameter |
| `AccessDenied` | read the action + resource in the message; fix that one permission |
| first SQS message is `s3:TestEvent` | normal — receive again |
| IAM "not authorized to assume" right after creating a role | propagation delay — retry after ~10s |

## 7. Cleanup
Reverse dependency order: scaling targets → service (scale to 0, delete, wait inactive) → task definitions → cluster →
logs → secrets → role policies → roles → ECR (`--force`) → security group (retry while ENIs release) → bucket (empty first) → queues.
Confirm by typing the resource name. Afterwards list what's left in EVERY region used, and check Billing the next day.

## Talking points
- CLI here for visibility; production = Terraform/CDK from CI with remote state and a reviewed plan.
- Fargate (serverless containers) vs EC2 launch type vs Lambda (≤15 min, event-driven, scales to zero).
- Scale Fargate with Application Auto Scaling on the service desired count (target tracking on CPU / ALB requests / SQS backlog per task) — not EC2 Auto Scaling Groups.
- Parameter Store SecureString (free, KMS, IAM) vs Secrets Manager (rotation, cross-account, often the enterprise standard).
