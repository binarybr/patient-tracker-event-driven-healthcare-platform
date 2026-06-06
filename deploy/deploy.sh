#!/usr/bin/env bash
#
# Build and (re)deploy the full single-host stack defined in docker-compose.prod.yml.
# Host only needs Docker — the service jars are compiled in a throwaway Maven container.
#
# Run from anywhere; the script locates the backend repo (its own parent) and expects the
# UI repo as a sibling:
#   <parent>/patient-tracker-microservices/      (this repo)
#   <parent>/patient-tracker-microservices-ui/   (UI repo, built by the compose `ui` service)
#
# First run:  cp .env.prod.example .env  &&  edit .env  &&  ./deploy/deploy.sh

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
UI_DIR="$(cd "$ROOT/.." && pwd)/patient-tracker-microservices-ui"
COMPOSE="docker compose -f docker-compose.prod.yml"

cd "$ROOT"

# ── Pre-flight checks ─────────────────────────────────────────────────────────
[ -f .env ] || { echo "ERROR: .env missing. Run: cp .env.prod.example .env  (then edit it)"; exit 1; }
[ -d "$UI_DIR" ] || { echo "ERROR: UI repo not found at $UI_DIR (must be a sibling of this repo)."; exit 1; }

# ── 1. Build all service jars in a Maven container (no JDK/Maven needed on host) ──
echo ">> Building service jars (Maven container)…"
docker run --rm \
  -v "$ROOT":/app -w /app \
  -v "$HOME/.m2":/root/.m2 \
  maven:3.9-eclipse-temurin-21 \
  mvn -q -DskipTests clean package

# ── 2. Build images (backend from jars, UI from the sibling repo) ─────────────
echo ">> Building images…"
$COMPOSE build

# ── 3. Start / update the stack ───────────────────────────────────────────────
echo ">> Starting stack…"
$COMPOSE up -d

echo
echo ">> Status:"
$COMPOSE ps
echo
echo ">> The UI is served on http://<this-host>:80  (open port 80 in the security group)."
echo ">> Tail logs:    $COMPOSE logs -f <service>"
echo ">> Stop:         $COMPOSE down        (add -v to also wipe MySQL/Redis data)"
