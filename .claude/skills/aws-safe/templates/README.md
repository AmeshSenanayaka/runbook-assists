# ECS Fargate deploy template (rehearsed)

Copy into the project (e.g. `infra/`), then from Git Bash or WSL:

    export AWS_PROFILE=default AWS_REGION=eu-west-2
    OPENAI_API_KEY=$(grep '^OPENAI_API_KEY=' ../.env | cut -d= -f2- | tr -d '\r"')   # never echo it
    APP=ca-extractor IMAGE=extractor:latest EXTRA_ENV="LLM_MODEL=gpt-4o-mini" ./deploy-ecs.sh all
    APP=ca-extractor ./cleanup-ecs.sh

Run step-by-step while explaining: push, secret, role, taskdef, network, service, test.
Change CPU: `CPU=1024 MEM=2048 APP=... IMAGE=... ./deploy-ecs.sh taskdef && ... ./deploy-ecs.sh service`

Built in: refuses root / emulator endpoint, prints the target account and asks to confirm, safe to re-run,
Git Bash path fix, secret via SSM SecureString (never in image or task definition), least-privilege execution role,
SG open only to your IP, prints stopped-task reason + logs on failure.

Interview framing: "This is my standard ECS deploy template; I'll adapt it. In production: Terraform from CI,
private subnets + VPC endpoints, ALB with HTTPS, separate task role, auto-scaling on requests or queue backlog."
