#!/usr/bin/env python3
"""PostToolUse: auto-format the edited file if a formatter is installed. Never blocks."""
import json, shutil, subprocess, sys

data = json.load(sys.stdin)
path = (data.get("tool_input") or {}).get("file_path", "")
cmds = []
if path.endswith(".py"):
    if shutil.which("ruff"): cmds = [["ruff", "format", path], ["ruff", "check", "--fix", "-q", path]]
    elif shutil.which("black"): cmds = [["black", "-q", path]]
elif path.endswith((".ts", ".tsx", ".js", ".json")) and shutil.which("npx"):
    cmds = [["npx", "--no-install", "prettier", "--write", path]]
for c in cmds:
    try: subprocess.run(c, capture_output=True, timeout=20)
    except Exception: pass
sys.exit(0)
