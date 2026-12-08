---
name: dockerize
description: Containerise the service with a production-grade Dockerfile and docker-compose, or debug a broken Dockerfile. Use for any Docker task.
---

# /dockerize

If debugging an existing Dockerfile: first run `docker build` and read the error, then list every issue
(build errors and bad practices) before changing anything.

Target Dockerfile checklist:
- Pinned slim base (`python:3.12-slim`, `eclipse-temurin:21-jre`, `node:22-alpine`); multi-stage for builds (Maven/npm).
- `WORKDIR`; copy the dependency manifest first, install, then copy the source (layer caching).
- No package caches (`pip --no-cache-dir`, `npm ci --omit=dev`).
- Non-root `USER`; `EXPOSE` matches the port the app really listens on; port configurable via env.
- `HEALTHCHECK` hitting `/health`; exec-form `CMD`/`ENTRYPOINT`; production server (gunicorn/uvicorn, java -jar).
- `.dockerignore` (.git, venv, node_modules, target, .env).
- No secrets in the image or build args.

docker-compose: one service per container; env from `.env` (not committed); `depends_on` with a healthcheck condition;
service names as hostnames; named volumes for data.

Verify and show the output of: `docker build`, `docker run` (or `compose up -d`), `curl /health`, `docker images` (size), `docker logs`.
