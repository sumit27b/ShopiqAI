#!/usr/bin/env bash
# Stops ShopIQ AI: frontend, backend, then the database container.
#
#   ./stop.sh           stop everything; the database data is kept
#   ./stop.sh --down    also remove the database container (its data volume is kept)
#
# Only processes started by start.sh are stopped (they are recorded in .run/).

set -u
cd "$(dirname "${BASH_SOURCE[0]}")" || exit 1
# shellcheck source=scripts/common.sh
. "./scripts/common.sh"

REMOVE_DB=0
case "${1:-}" in
  --down) REMOVE_DB=1 ;;
  '') ;;
  *) fail "Unknown option: $1" "    Usage: ./stop.sh [--down]" ;;
esac

stop_service() {
  local name="$1" pidfile="$RUN_DIR/$1.pid"
  step "Stopping $name"
  if [ ! -f "$pidfile" ]; then
    ok "not running (no pid file)"
    return 0
  fi
  local pid
  pid="$(cat "$pidfile")"
  if ! kill -0 "$pid" 2>/dev/null; then
    ok "already stopped"
    rm -f "$pidfile"
    return 0
  fi
  kill_tree "$pid"
  local waited=0
  while kill -0 "$pid" 2>/dev/null && [ "$waited" -lt 15 ]; do
    sleep 1
    waited=$((waited + 1))
  done
  if kill -0 "$pid" 2>/dev/null; then
    warn "did not stop after 15s; forcing it"
    pkill -9 -P "$pid" 2>/dev/null || true
    kill -9 "$pid" 2>/dev/null || true
  fi
  rm -f "$pidfile"
  ok "stopped"
}

# Ports and tools are not needed to stop, so Docker is only touched if it is running.
stop_service frontend
stop_service backend

step "Stopping the database container"
if ! command -v docker >/dev/null 2>&1 || ! docker info >/dev/null 2>&1; then
  ok "Docker is not running; nothing to stop"
else
  if docker ps -a --format '{{.Names}}' | grep -qx 'shopiqai-db'; then
    if [ "$REMOVE_DB" -eq 1 ]; then
      if docker compose version >/dev/null 2>&1; then
        (cd "$ROOT" && docker compose down) >"$LOG_DIR/db-stop.log" 2>&1 || warn "docker compose down reported an error; see logs/db-stop.log"
      else
        docker rm -f shopiqai-db >"$LOG_DIR/db-stop.log" 2>&1 || warn "could not remove shopiqai-db; see logs/db-stop.log"
      fi
      ok "database container removed (data volume kept)"
    else
      docker stop shopiqai-db >"$LOG_DIR/db-stop.log" 2>&1 || warn "could not stop shopiqai-db; see logs/db-stop.log"
      ok "database container stopped (data kept)"
    fi
  else
    ok "database container does not exist"
  fi
fi

printf '\n%sShopIQ AI is stopped.%s Start it again with ./start.sh\n' "$C_GREEN$C_BOLD" "$C_OFF"
