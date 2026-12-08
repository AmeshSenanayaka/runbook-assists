#!/usr/bin/env bash
# Portable hook launcher: finds a real Python on Linux/WSL, Git Bash or Windows.
# Usage: bash run.sh <script.py> <fail-mode: closed|open>
HOOK="$(dirname "$0")/$1"; MODE="${2:-open}"
INPUT="$(cat)"                                   # read stdin once, replay it to Python
for p in python3 python py "$USERPROFILE/anaconda3/python.exe" "$HOME/anaconda3/python.exe"; do
  if command -v "$p" >/dev/null 2>&1 && "$p" -c "import sys" >/dev/null 2>&1; then
    printf '%s' "$INPUT" | "$p" "$HOOK"; exit $?
  fi
done
if [ "$MODE" = "closed" ]; then
  echo "Hook $1 could not run (no Python found) - blocking for safety. Fix Python on PATH or edit .claude/hooks/run.sh." >&2
  exit 2                                          # fail CLOSED: guardrail must not silently disappear
fi
exit 0                                            # fail open for non-safety hooks (formatter)
