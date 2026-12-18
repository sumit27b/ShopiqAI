#!/usr/bin/env bash
# Shared helpers for start.sh and stop.sh. This file is sourced, not run.
#
# Works on Linux and macOS with bash 3.2 or later. On Windows, run the scripts from WSL or Git Bash.

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="$ROOT/.run"
LOG_DIR="$ROOT/logs"
mkdir -p "$RUN_DIR" "$LOG_DIR"

# Colours only when the output is a terminal.
if [ -t 1 ]; then
  C_RED=$'\033[31m'; C_GREEN=$'\033[32m'; C_YELLOW=$'\033[33m'; C_BOLD=$'\033[1m'; C_OFF=$'\033[0m'
else
  C_RED=""; C_GREEN=""; C_YELLOW=""; C_BOLD=""; C_OFF=""
fi

step() { printf '\n%s==> %s%s\n' "$C_BOLD" "$*" "$C_OFF"; }
ok()   { printf '    %s[ok]%s %s\n' "$C_GREEN" "$C_OFF" "$*"; }
note() { printf '    %s[..]%s %s\n' "$C_YELLOW" "$C_OFF" "$*"; }
warn() { printf '    %s[!]%s  %s\n' "$C_YELLOW" "$C_OFF" "$*"; }

# fail "<what went wrong>" "<exact error or fix>"  -- prints both and exits with status 1.
fail() {
  printf '\n%sFAILED:%s %s\n' "$C_RED" "$C_OFF" "$1" >&2
  if [ -n "${2:-}" ]; then
    printf '%s\n' "$2" >&2
  fi
  printf '\nNothing else was started after this point. Fix the problem above and run ./start.sh again.\n' >&2
  exit 1
}

# last_lines <file> [count]  -- the tail of a log, indented, for error messages.
last_lines() {
  if [ -f "$1" ]; then
    tail -n "${2:-25}" "$1" | sed 's/^/        | /'
  else
    echo "        (no output was written to $1)"
  fi
}

# error_lines <file>  -- the lines that name the real cause in a Spring or Maven log.
error_lines() {
  if [ -f "$1" ]; then
    grep -E 'APPLICATION FAILED|Caused by|ERROR|Exception|BUILD FAILURE|\[ERROR\]|Error:' "$1" \
      | grep -v 'BeanPostProcessorChecker' | tail -n 8 | sed 's/^/        | /'
  fi
}

# run_logged <log> <what> <command...>  -- runs a command, keeps its output in <log>, fails with its tail.
run_logged() {
  local log="$1" what="$2"
  shift 2
  note "$what"
  "$@" >"$log" 2>&1
  local status=$?
  if [ "$status" -ne 0 ]; then
    fail "$what failed (exit code $status)" \
      "    Command: $*
    Last lines of $log:
$(last_lines "$log" 30)"
  fi
}

# port_busy <port>  -- true when something is already listening on localhost:<port>.
port_busy() {
  (echo >/dev/tcp/127.0.0.1/"$1") >/dev/null 2>&1
}

# free_port <preferred> [attempts]  -- prints the preferred port, or the next free one after it.
free_port() {
  local port="$1" tries=0
  while [ "$tries" -lt "${2:-20}" ]; do
    if ! port_busy "$port"; then
      echo "$port"
      return 0
    fi
    port=$((port + 1))
    tries=$((tries + 1))
  done
  return 1
}

# pid_alive <pidfile>  -- true when the pid in the file belongs to a running process.
pid_alive() {
  [ -f "$1" ] && kill -0 "$(cat "$1")" 2>/dev/null
}

# kill_tree <pid>  -- stops a process and everything it started (Maven forks Java, npm forks Vite).
kill_tree() {
  local pid="$1" child
  for child in $(pgrep -P "$pid" 2>/dev/null); do
    kill_tree "$child"
  done
  kill "$pid" 2>/dev/null
}

# wait_for_http <url> <seconds> <pidfile> <expected text> <log> <what>
# Polls the URL until the body contains the expected text. Fails early if the process has died.
wait_for_http() {
  local url="$1" seconds="$2" pidfile="$3" expect="$4" log="$5" what="$6"
  local waited=0 body
  while [ "$waited" -lt "$seconds" ]; do
    body="$(curl -s -m 3 "$url" 2>/dev/null || true)"
    case "$body" in
      *"$expect"*) return 0 ;;
    esac
    if ! pid_alive "$pidfile"; then
      fail "$what stopped while starting" \
        "    Exact error from $log:
$(error_lines "$log")
    Last lines of $log:
$(last_lines "$log" 20)"
    fi
    sleep 2
    waited=$((waited + 2))
  done
  # Do not leave a half-started process running behind a failure message.
  if pid_alive "$pidfile"; then
    kill_tree "$(cat "$pidfile")"
  fi
  rm -f "$pidfile"
  fail "$what did not become ready within ${seconds}s" \
    "    It was still starting when the wait ended. First run downloads take longer; try again or raise the timeout.
    Exact error from $log (if any):
$(error_lines "$log")
    Last lines of $log:
$(last_lines "$log" 20)"
}

# load_env  -- reads .env as data (KEY=VALUE per line). The file is never executed, so values with spaces are fine.
load_env() {
  local envfile="$ROOT/.env" line key value
  if [ ! -f "$envfile" ]; then
    if [ -f "$ROOT/.env.example" ]; then
      cp "$ROOT/.env.example" "$envfile"
      warn "Created .env from .env.example. Open it and set DB_PASSWORD, then run ./start.sh again."
      fail ".env was just created and needs DB_PASSWORD" "    Edit $envfile and set DB_PASSWORD to any password."
    else
      fail "No .env file and no .env.example" "    Create $envfile with at least DB_PASSWORD=<password>."
    fi
  fi
  while IFS= read -r line || [ -n "$line" ]; do
    line="${line%$'\r'}"
    case "$line" in
      ''|'#'*) continue ;;
    esac
    key="${line%%=*}"
    value="${line#*=}"
    if [[ ! "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]]; then
      continue
    fi
    # Strip one pair of matching surrounding quotes.
    case "$value" in
      \"*\") value="${value:1:${#value}-2}" ;;
      \'*\') value="${value:1:${#value}-2}" ;;
    esac
    export "$key=$value"
  done <"$envfile"
}

# check_tool <command> <install hint>
check_tool() {
  if ! command -v "$1" >/dev/null 2>&1; then
    fail "$1 is not installed" "    $2"
  fi
  ok "$1 found"
}

# check_versions  -- Docker, Java 21+, Maven, Node 20.19+, npm, curl.
check_versions() {
  step "Checking required tools"
  check_tool curl "Install curl with your package manager (for example: sudo apt install curl, or brew install curl)."
  check_tool docker "Install Docker: https://docs.docker.com/get-docker/ (Docker Desktop on macOS and Windows)."
  if ! docker info >/dev/null 2>&1; then
    fail "Docker is installed but the daemon is not running" \
      "    Start Docker Desktop (or run: sudo systemctl start docker), wait until it says it is running, then try again.
    Exact error from 'docker info':
$(docker info 2>&1 | tail -n 3 | sed 's/^/        | /')"
  fi
  ok "Docker daemon is running"

  if docker compose version >/dev/null 2>&1; then
    COMPOSE=(docker compose)
  elif command -v docker-compose >/dev/null 2>&1; then
    COMPOSE=(docker-compose)
  else
    fail "Docker Compose is not available" "    Install the Compose plugin: https://docs.docker.com/compose/install/"
  fi
  ok "Compose found: ${COMPOSE[*]}"

  check_tool java "Install a Java 21 JDK, for example: sudo apt install openjdk-21-jdk, or brew install openjdk@21."
  local major
  major="$(java -version 2>&1 | sed -n 's/.*version "\([0-9][0-9]*\).*/\1/p' | head -n 1)"
  if [ -z "$major" ] || [ "$major" -lt 21 ]; then
    fail "Java 21 or later is required; found ${major:-an unknown version}" \
      "    Install a Java 21 JDK and make sure 'java -version' shows 21. Exact output:
$(java -version 2>&1 | head -n 2 | sed 's/^/        | /')"
  fi
  ok "Java $major found"

  check_tool mvn "Install Apache Maven 3.9 or later: https://maven.apache.org/install.html"
  ok "Maven found: $(mvn -v 2>/dev/null | head -n 1 | sed $'s/\x1b\\[[0-9;]*m//g')"

  check_tool node "Install Node.js 20.19 or later: https://nodejs.org/"
  local nodever major_n minor_n
  nodever="$(node -p 'process.versions.node' 2>/dev/null)"
  major_n="${nodever%%.*}"
  minor_n="${nodever#*.}"
  minor_n="${minor_n%%.*}"
  if [ -z "$major_n" ] || { [ "$major_n" -lt 20 ] || { [ "$major_n" -eq 20 ] && [ "$minor_n" -lt 19 ]; }; }; then
    fail "Node.js 20.19 or later is required; found ${nodever:-unknown}" "    Install Node.js 20.19 or later from https://nodejs.org/ and run again."
  fi
  ok "Node.js $nodever found"

  check_tool npm "npm normally comes with Node.js. Reinstall Node.js 20.19 or later."
  ok "npm $(npm -v 2>/dev/null) found"
}
