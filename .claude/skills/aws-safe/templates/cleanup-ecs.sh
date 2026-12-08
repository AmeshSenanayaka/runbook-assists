#!/usr/bin/env bash
# Delete everything deploy-ecs.sh created for $APP. Usage: APP=ca-extractor ./cleanup-ecs.sh
set -uo pipefail                                    # no -e: keep going if something is already gone
export MSYS_NO_PATHCONV=1 AWS_PAGER=""
: "${APP:?set APP}"
export AWS_REGION="${AWS_REGION:-eu-west-2}" AWS_DEFAULT_REGION="${AWS_REGION:-eu-west-2}"
cd "$(dirname "$0")"
ACCT=$(aws sts get-caller-identity --query Account --output text)
CLUSTER="$APP-cluster" ROLE="$APP-exec" SG_NAME="$APP-sg"
echo "DELETE all '$APP' resources in account=$ACCT region=$AWS_REGION (incl. ECR images, SSM secret)."
read -rp "Type the app name to confirm: " a; [ "$a" = "$APP" ] || { echo "aborted"; exit 1; }

aws application-autoscaling deregister-scalable-target --service-namespace ecs \
  --resource-id "service/$CLUSTER/$APP" --scalable-dimension ecs:service:DesiredCount 2>/dev/null && echo "autoscaling removed"
aws ecs update-service --cluster "$CLUSTER" --service "$APP" --desired-count 0 >/dev/null 2>&1
aws ecs delete-service --cluster "$CLUSTER" --service "$APP" --force >/dev/null 2>&1 && \
  { echo "service deleting..."; aws ecs wait services-inactive --cluster "$CLUSTER" --services "$APP"; }
for td in $(aws ecs list-task-definitions --family-prefix "$APP" --query 'taskDefinitionArns[]' --output text); do
  aws ecs deregister-task-definition --task-definition "$td" >/dev/null; done; echo "task definitions deregistered"
aws ecs delete-cluster --cluster "$CLUSTER" >/dev/null 2>&1 && echo "cluster deleted"
aws logs delete-log-group --log-group-name "/ecs/$APP" 2>/dev/null && echo "log group deleted"
aws ssm delete-parameter --name "/$APP/secret" 2>/dev/null && echo "ssm parameter deleted"
aws iam delete-role-policy --role-name "$ROLE" --policy-name read-app-secret 2>/dev/null
aws iam detach-role-policy --role-name "$ROLE" --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy 2>/dev/null
aws iam delete-role --role-name "$ROLE" 2>/dev/null && echo "role deleted"
aws ecr delete-repository --repository-name "$APP" --force >/dev/null 2>&1 && echo "ecr repo deleted"
SG=$(aws ec2 describe-security-groups --filters Name=group-name,Values="$SG_NAME" --query 'SecurityGroups[0].GroupId' --output text)
if [ "$SG" != "None" ]; then
  for i in 1 2 3 4 5 6; do aws ec2 delete-security-group --group-id "$SG" 2>/dev/null && { echo "sg deleted"; break; }; echo "sg still in use, retry in 20s"; sleep 20; done
fi
rm -rf ".ecs-$APP"
echo "Done. Check Billing tomorrow."
