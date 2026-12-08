#!/usr/bin/env python3
"""PreToolUse guard for Bash: block dangerous commands, ask before AWS changes."""
import json, re, sys

data = json.load(sys.stdin)
cmd = (data.get("tool_input") or {}).get("command", "")

BLOCK = [
    (r"\brm\s+-[a-z]*r[a-z]*f|\brm\s+-[a-z]*f[a-z]*r", "recursive force delete"),
    (r"\bgit\s+push\b.*(--force|-f\b)", "force push"),
    (r"\bgit\s+reset\s+--hard", "hard reset"),
    (r"(cat|less|more|head|tail|type)\s+[^|;]*\.env\b", "printing an env/secrets file"),
    (r"aws\s+configure\s+get\s+aws_secret_access_key|cat\s+[^|;]*\.aws/credentials", "printing AWS secrets"),
    (r"AdministratorAccess", "admin IAM policy (use least privilege)"),
]
for pat, why in BLOCK:
    if re.search(pat, cmd):
        print(f"Blocked by guard hook: {why}. Ask the human for a safer alternative.", file=sys.stderr)
        sys.exit(2)  # exit 2 = block, stderr goes back to Claude

# AWS commands that change resources -> require human approval
AWS_MUTATE = r"\baws\s+(--\S+\s+\S+\s+)*\S+\s+(create|delete|put|update|attach|detach|remove|add|rb|mb|rm|cp|mv|sync|tag|untag|set|modify|terminate|run|start|stop|invoke|send|purge)"
if re.search(AWS_MUTATE, cmd):
    print(json.dumps({"hookSpecificOutput": {
        "hookEventName": "PreToolUse",
        "permissionDecision": "ask",
        "permissionDecisionReason": "AWS command that changes resources - human approval required (aws-safe)."}}))
sys.exit(0)
