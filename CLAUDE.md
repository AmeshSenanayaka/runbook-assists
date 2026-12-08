# Working agreement (timed interview — speed with verification)

## Context
- Live, timed technical interview: ~35-40 min per task. Prefer a working thin slice over completeness.
- A human engineer is driving and must be able to explain every change. Keep diffs small and readable.

## Stack (edit before starting)
- Language:  Java 21 + Spring Boot 3 + JUnit 5 
- Runtime: Docker, WSL (Linux), AWS CLI v2. Region: <eu-west-2>. Profile: <default>.

## Rules
- Workflow: /spec → /implement → /pr-review. Containers: /dockerize. AWS: /aws-safe. LLM features: /ai-agent.
- Do not add dependencies without asking. Pin versions you do add.
- Config via environment variables. Never hard-code credentials, account IDs, regions, or API keys. Never print secrets.
- Write or update tests with every change and RUN them before saying "done". Report the actual test output.
- Never run AWS commands that create, change or delete resources without showing the command and waiting for approval.
- No destructive git or file operations (reset --hard, rm -rf, force push).
- If something is ambiguous, list the question for the human instead of guessing silently; state any assumption you make.
- Keep answers short: what you changed, how you verified it, what is left.
