#!/usr/bin/env bash
# Deploy a local Docker image to ECS Fargate (public subnet, no ALB) - demo/interview grade.
# Re-runnable: each step checks what already exists.
#
# Usage:
#   APP=ca-extractor IMAGE=extractor:latest ./deploy-ecs.sh all
#   APP=ca-extractor IMAGE=extractor:latest ./deploy-ecs.sh push|secret|role|taskdef|network|service|test
#
# Optional env: AWS_PROFILE, AWS_REGION (default eu-west-2), PORT (8080), CPU (512), MEM (1024),
#   HEALTH_PATH (/health), SECRET_ENV (OPENAI_API_KEY - read from your shell, stored in SSM),
#   EXTRA_ENV ("KEY=VAL,KEY2=VAL2" plain env vars), YES=1 (skip confirmation)
set -euo pipefail
export MSYS_NO_PATHCONV=1 AWS_PAGER=""          # Git Bash: stop /path rewriting; no CLI pager
: "${APP:?set APP, e.g. APP=ca-extractor}"
: "${IMAGE:?set IMAGE (local docker image), e.g. IMAGE=extractor:latest}"
export AWS_REGION="${AWS_REGION:-eu-west-2}" AWS_DEFAULT_REGION="${AWS_REGION:-eu-west-2}"
PORT="${PORT:-8080}" CPU="${CPU:-512}" MEM="${MEM:-1024}" HEALTH_PATH="${HEALTH_PATH:-/health}"
SECRET_ENV="${SECRET_ENV:-OPENAI_API_KEY}" EXTRA_ENV="${EXTRA_ENV:-}"
cd "$(dirname "$0")"; W=".ecs-$APP"; mkdir -p "$W"   # generated JSON + state (relative paths work with Windows aws.exe)

[ -z "${AWS_ENDPOINT_URL:-}" ] || { echo "AWS_ENDPOINT_URL is set (emulator?) - unset it for real AWS" >&2; exit 1; }
ACCT=$(aws sts get-caller-identity --query Account --output text)
CALLER=$(aws sts get-caller-identity --query Arn --output text)
case "$CALLER" in *:root) echo "Refusing to run as root user" >&2; exit 1;; esac
CLUSTER="$APP-cluster" ROLE="$APP-exec" SG_NAME="$APP-sg" LOGS="/ecs/$APP" PARAM="/$APP/secret"
PARAM_ARN="arn:aws:ssm:$AWS_REGION:$ACCT:parameter$PARAM"
log(){ printf '\n\033[1;36m== %s\033[0m\n' "$*"; }

confirm(){
  echo "Target: account=$ACCT region=$AWS_REGION caller=$CALLER app=$APP image=$IMAGE"
  [ "${YES:-}" = "1" ] || { read -rp "Proceed? [y/N] " a; [ "$a" = "y" ]; }
}

step_push(){
  log "1/6 ECR: create repo (if missing) + push $IMAGE"
  aws ecr describe-repositories --repository-names "$APP" >/dev/null 2>&1 || \
    aws ecr create-repository --repository-name "$APP" --image-scanning-configuration scanOnPush=true >/dev/null
  local uri tag; uri=$(aws ecr describe-repositories --repository-names "$APP" --query 'repositories[0].repositoryUri' --output text)
  tag=$(git rev-parse --short HEAD 2>/dev/null || date +%Y%m%d%H%M)
  aws ecr get-login-password | docker login --username AWS --password-stdin "${uri%%/*}"
  docker tag "$IMAGE" "$uri:$tag"; docker push "$uri:$tag"
  echo "$uri:$tag" > "$W/image"; echo "pushed $uri:$tag"
}

step_secret(){
  log "2/6 SSM: store \$$SECRET_ENV as SecureString $PARAM"
  local val="${!SECRET_ENV:-}"
  if [ -n "$val" ]; then
    aws ssm put-parameter --name "$PARAM" --type SecureString --value "$val" --overwrite >/dev/null
    echo "stored (length ${#val})"
  elif aws ssm get-parameter --name "$PARAM" >/dev/null 2>&1; then echo "not set in shell; existing parameter kept"
  else echo "WARNING: \$$SECRET_ENV not set and no parameter exists - container will start without it"; fi
}

step_role(){
  log "3/6 IAM: execution role $ROLE (ECR pull, logs, read only $PARAM)"
  cat > "$W/trust.json" <<J
{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ecs-tasks.amazonaws.com"},"Action":"sts:AssumeRole"}]}
J
  aws iam get-role --role-name "$ROLE" >/dev/null 2>&1 || \
    aws iam create-role --role-name "$ROLE" --assume-role-policy-document "file://$W/trust.json" >/dev/null
  aws iam attach-role-policy --role-name "$ROLE" --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy
  cat > "$W/ssm.json" <<J
{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":"ssm:GetParameters","Resource":"$PARAM_ARN"}]}
J
  aws iam put-role-policy --role-name "$ROLE" --policy-name read-app-secret --policy-document "file://$W/ssm.json"
  echo "role ready: arn:aws:iam::$ACCT:role/$ROLE"
}

step_taskdef(){
  log "4/6 Logs + cluster + task definition (cpu=$CPU mem=$MEM)"
  [ -s "$W/image" ] || { echo "run 'push' first" >&2; exit 1; }
  aws logs describe-log-groups --log-group-name-prefix "$LOGS" --query 'logGroups[0].logGroupName' --output text | grep -qx "$LOGS" || \
    aws logs create-log-group --log-group-name "$LOGS"
  aws logs put-retention-policy --log-group-name "$LOGS" --retention-in-days 3
  aws ecs create-cluster --cluster-name "$CLUSTER" >/dev/null     # idempotent
  local env_json="" secrets_json=""
  IFS=',' read -ra kvs <<< "$EXTRA_ENV"
  for kv in "${kvs[@]}"; do [ -n "$kv" ] && env_json+="{\"name\":\"${kv%%=*}\",\"value\":\"${kv#*=}\"},"; done
  aws ssm get-parameter --name "$PARAM" >/dev/null 2>&1 && secrets_json="{\"name\":\"$SECRET_ENV\",\"valueFrom\":\"$PARAM_ARN\"}"
  cat > "$W/taskdef.json" <<J
{
  "family": "$APP", "networkMode": "awsvpc", "requiresCompatibilities": ["FARGATE"],
  "cpu": "$CPU", "memory": "$MEM",
  "runtimePlatform": {"cpuArchitecture": "X86_64", "operatingSystemFamily": "LINUX"},
  "executionRoleArn": "arn:aws:iam::$ACCT:role/$ROLE",
  "containerDefinitions": [{
    "name": "$APP", "image": "$(cat "$W/image")", "essential": true,
    "portMappings": [{"containerPort": $PORT, "protocol": "tcp"}],
    "environment": [${env_json%,}],
    "secrets": [${secrets_json}],
    "healthCheck": {"command": ["CMD-SHELL", "curl -fsS http://localhost:$PORT$HEALTH_PATH || wget -qO- http://localhost:$PORT$HEALTH_PATH || exit 1"],
                    "interval": 15, "timeout": 5, "retries": 3, "startPeriod": 60},
    "logConfiguration": {"logDriver": "awslogs", "options": {
      "awslogs-group": "$LOGS", "awslogs-region": "$AWS_REGION", "awslogs-stream-prefix": "app"}}
  }]
}
J
  aws ecs register-task-definition --cli-input-json "file://$W/taskdef.json" \
    --query 'taskDefinition.[family,revision,cpu,memory]' --output text
}

step_network(){
  log "5/6 Network: default VPC + SG allowing $PORT from your IP"
  local vpc subnets sg myip
  vpc=$(aws ec2 describe-vpcs --filters Name=isDefault,Values=true --query 'Vpcs[0].VpcId' --output text)
  [ "$vpc" != "None" ] || { echo "no default VPC: run 'aws ec2 create-default-vpc'" >&2; exit 1; }
  subnets=$(aws ec2 describe-subnets --filters Name=vpc-id,Values="$vpc" --query 'Subnets[].SubnetId' --output text | tr '\t' ',')
  sg=$(aws ec2 describe-security-groups --filters Name=group-name,Values="$SG_NAME" Name=vpc-id,Values="$vpc" --query 'SecurityGroups[0].GroupId' --output text)
  [ "$sg" != "None" ] || sg=$(aws ec2 create-security-group --group-name "$SG_NAME" --description "$APP demo" --vpc-id "$vpc" --query GroupId --output text)
  myip=$(curl -s https://checkip.amazonaws.com | tr -d '\r\n')
  aws ec2 authorize-security-group-ingress --group-id "$sg" --protocol tcp --port "$PORT" --cidr "$myip/32" >/dev/null 2>&1 || echo "(ingress rule for $myip already present)"
  printf '%s\n%s\n' "$subnets" "$sg" > "$W/network"
  echo "vpc=$vpc subnets=$subnets sg=$sg allowed=$myip/32"
}

step_service(){
  log "6/6 Service: create or roll to latest task definition"
  [ -s "$W/network" ] || step_network
  local subnets sg status; subnets=$(sed -n 1p "$W/network"); sg=$(sed -n 2p "$W/network")
  status=$(aws ecs describe-services --cluster "$CLUSTER" --services "$APP" --query 'services[0].status' --output text 2>/dev/null || true)
  if [ "$status" = "ACTIVE" ]; then
    aws ecs update-service --cluster "$CLUSTER" --service "$APP" --task-definition "$APP" --force-new-deployment >/dev/null
  else
    aws ecs create-service --cluster "$CLUSTER" --service-name "$APP" --task-definition "$APP" \
      --desired-count 1 --launch-type FARGATE \
      --network-configuration "awsvpcConfiguration={subnets=[$subnets],securityGroups=[$sg],assignPublicIp=ENABLED}" >/dev/null
  fi
  echo "waiting for stable (1-3 min)..."
  if ! aws ecs wait services-stable --cluster "$CLUSTER" --services "$APP"; then
    echo "NOT stable. Last stopped task reason:"
    local t; t=$(aws ecs list-tasks --cluster "$CLUSTER" --desired-status STOPPED --query 'taskArns[0]' --output text)
    [ "$t" != "None" ] && aws ecs describe-tasks --cluster "$CLUSTER" --tasks "$t" --query 'tasks[0].[stoppedReason,containers[0].reason]' --output text
    aws logs tail "$LOGS" --since 15m | tail -40; exit 1
  fi
  echo "STABLE"
}

step_test(){
  log "Test: public IP + $HEALTH_PATH"
  local task eni ip
  task=$(aws ecs list-tasks --cluster "$CLUSTER" --service-name "$APP" --query 'taskArns[0]' --output text)
  eni=$(aws ecs describe-tasks --cluster "$CLUSTER" --tasks "$task" --query "tasks[0].attachments[0].details[?name=='networkInterfaceId'].value" --output text)
  ip=$(aws ec2 describe-network-interfaces --network-interface-ids "$eni" --query 'NetworkInterfaces[0].Association.PublicIp' --output text)
  echo "URL: http://$ip:$PORT"; echo "$ip" > "$W/ip"
  curl -fsS --max-time 10 "http://$ip:$PORT$HEALTH_PATH" && echo
}

STEP="${1:-all}"
confirm
case "$STEP" in
  push) step_push;; secret) step_secret;; role) step_role;; taskdef) step_taskdef;;
  network) step_network;; service) step_service;; test) step_test;;
  all) step_push; step_secret; step_role; step_taskdef; step_network; step_service; step_test;;
  *) echo "unknown step: $STEP" >&2; exit 1;;
esac
