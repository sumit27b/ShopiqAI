#!/usr/bin/env bash
# Starts ShopIQ AI: database, then backend, then frontend. Each step waits for the one before it.
#
#   ./start.sh          start everything
#   ./stop.sh           stop everything
#
# If a step fails, the script stops there and prints the exact error and the log to check.
# Logs are in ./logs/. Set BACKEND_TIMEOUT=600 in the environment for a slow first build.

set -u
cd "$(dirname "${BASH_SOURCE[0]}")" || exit 1
# shellcheck source=scripts/common.sh
. "./scripts/common.sh"

BACKEND_TIMEOUT="${BACKEND_TIMEOUT:-300}"
FRONTEND_TIMEOUT="${FRONTEND_TIMEOUT:-120}"
DB_TIMEOUT="${DB_TIMEOUT:-90}"

check_versions
load_env

# Ports. The defaults come from .env (DB_PORT) or from the app's own defaults.
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-shopiqai}"
DB_USERNAME="${DB_USERNAME:-shopiqai}"
[ -n "${DB_PASSWORD:-}" ] || fail "DB_PASSWORD is empty in .env" "    Set DB_PASSWORD=<any password> in $ROOT/.env and run again."

step "Database (PostgreSQL 17 with pgvector, in Docker)"
if docker ps --format '{{.Names}}' | grep -qx 'shopiqai-db'; then
  ok "already running on port $DB_PORT"
else
  if port_busy "$DB_PORT"; then
    fail "Port $DB_PORT is already in use by another program" \
      "    Something else is listening on port $DB_PORT (often a local PostgreSQL service).
    Pick a free port: set DB_PORT=5434 in .env (and set it the same way for future runs), then run ./start.sh again.
    Find the owner with: sudo ss -ltnp 'sport = :$DB_PORT'"
  fi
  run_logged "$LOG_DIR/db.log" "Starting the database container" \
    "${COMPOSE[@]}" -f "$ROOT/docker-compose.yml" up -d db
  waited=0
  health=""
  while [ "$waited" -lt "$DB_TIMEOUT" ]; do
    health="$(docker inspect -f '{{.State.Health.Status}}' shopiqai-db 2>/dev/null || echo missing)"
    [ "$health" = "healthy" ] && break
    if [ "$health" = "unhealthy" ]; then
      break
    fi
    sleep 2
    waited=$((waited + 2))
  done
  if [ "$health" != "healthy" ]; then
    fail "The database container did not become healthy (status: $health)" \
      "    Exact output of the database container:
$(docker logs --tail 15 shopiqai-db 2>&1 | sed 's/^/        | /')
    Full compose output: $LOG_DIR/db.log"
  fi
  ok "healthy on port $DB_PORT"
fi

step "Backend (Spring Boot API)"
BACKEND_PORT="${PORT:-8080}"
if pid_alive "$RUN_DIR/backend.pid" && curl -s -m 3 "http://localhost:$BACKEND_PORT/actuator/health" 2>/dev/null | grep -q '"UP"'; then
  ok "already running on port $BACKEND_PORT (pid $(cat "$RUN_DIR/backend.pid"))"
else
  chosen="$(free_port "$BACKEND_PORT")" || fail "No free port found for the backend starting at $BACKEND_PORT" \
    "    Free a port or set PORT=<number> in .env, then run again."
  if [ "$chosen" != "$BACKEND_PORT" ]; then
    warn "port $BACKEND_PORT is in use by another program; the backend will use $chosen"
  fi
  BACKEND_PORT="$chosen"
  note "Starting the backend on port $BACKEND_PORT (first run downloads libraries and can take a few minutes)"
  (
    cd "$ROOT/backend" || exit 1
    exec env PORT="$BACKEND_PORT" mvn -q spring-boot:run
  ) >"$LOG_DIR/backend.log" 2>&1 &
  echo $! >"$RUN_DIR/backend.pid"
  wait_for_http "http://localhost:$BACKEND_PORT/actuator/health" "$BACKEND_TIMEOUT" \
    "$RUN_DIR/backend.pid" '"status":"UP"' "$LOG_DIR/backend.log" "The backend"
  ok "running on http://localhost:$BACKEND_PORT (log: logs/backend.log)"
fi

step "Frontend (React app, Vite dev server)"
FRONTEND_PORT="$(free_port 5173)" || fail "No free port found for the frontend starting at 5173" \
  "    Free a port, then run again."
if pid_alive "$RUN_DIR/frontend.pid" && curl -s -m 3 -o /dev/null -w '%{http_code}' "http://localhost:$FRONTEND_PORT/" 2>/dev/null | grep -q 200; then
  ok "already running"
else
  if [ ! -d "$ROOT/frontend/node_modules" ] || [ "$ROOT/frontend/package-lock.json" -nt "$ROOT/frontend/node_modules/.package-lock.json" ]; then
    if [ -f "$ROOT/frontend/package-lock.json" ]; then
      run_logged "$LOG_DIR/npm-install.log" "Installing frontend packages (npm ci)" \
        bash -c "cd '$ROOT/frontend' && npm ci"
    else
      run_logged "$LOG_DIR/npm-install.log" "Installing frontend packages (npm install)" \
        bash -c "cd '$ROOT/frontend' && npm install"
    fi
  else
    ok "frontend packages already installed"
  fi
  note "Starting the frontend on port $FRONTEND_PORT"
  (
    cd "$ROOT/frontend" || exit 1
    exec env VITE_BACKEND_URL="http://localhost:$BACKEND_PORT" npm run dev -- --host localhost --strictPort --port "$FRONTEND_PORT"
  ) >"$LOG_DIR/frontend.log" 2>&1 &
  echo $! >"$RUN_DIR/frontend.pid"
  wait_for_http "http://localhost:$FRONTEND_PORT/" "$FRONTEND_TIMEOUT" \
    "$RUN_DIR/frontend.pid" "<div id=\"root\">" "$LOG_DIR/frontend.log" "The frontend"
  ok "running (log: logs/frontend.log)"
fi

printf '\n%sShopIQ AI is running.%s\n' "$C_GREEN$C_BOLD" "$C_OFF"
printf '    App:      http://localhost:%s\n' "$FRONTEND_PORT"
printf '    API:      http://localhost:%s/api/categories\n' "$BACKEND_PORT"
printf '    Health:   http://localhost:%s/actuator/health\n' "$BACKEND_PORT"
printf '    Stop it:  ./stop.sh\n'
