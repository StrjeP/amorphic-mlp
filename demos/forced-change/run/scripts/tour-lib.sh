# tour-lib.sh: what the forced change demo's tours share. Sourced by tour-*.sh, never run by itself.
ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8500}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
LOG="$RUN_DIR/tour.log"

bold()  { printf '\n\033[1m%s\033[0m\n' "$*"; }
dim()   { printf '\033[2m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
red()   { printf '\033[31m%s\033[0m\n' "$*"; }
para()  { printf '%s\n' "$*" | fold -s -w 100 | sed 's/ *$//'; }
note()  { printf '%s\n' "$*" | fold -s -w 96 | sed -e 's/ *$//' -e '1s/^/  /' -e '2,$s/^/    /'; }

pause() {
  if [[ "$PAUSE" == true ]]; then
    printf '\n'
    read -r -p "${1:-Press Enter to go on} (Ctrl-C to stop) " _
  fi
}

# Runs a demo command with its output in the log. On failure, shows the end of the log and stops.
run() {
  printf '\n$ %s %s\n' "$DEMO_NAME" "$*" >> "$LOG"
  if ! "$DEMO" "$@" >> "$LOG" 2>&1; then
    red "  $DEMO_NAME $* failed. The end of $LOG:"
    tail -15 "$LOG" | sed 's/^/    /'
    exit 1
  fi
}

# Runs a demo command, and shows what it printed below its heading.
show() {
  local out
  printf '\n$ %s %s\n' "$DEMO_NAME" "$*" >> "$LOG"
  out="$("$DEMO" "$@" 2>&1)" || { red "  $DEMO_NAME $* failed:"; printf '%s\n' "$out" | tail -15; exit 1; }
  printf '%s\n' "$out" >> "$LOG"
  printf '%s\n' "$out" | sed -n '/^.\[1m/,$p' | sed -e 1d -e 's/^/  /' -e 's/ *$//'
}

get() { curl -fsS "$APP_URL$1"; }
trial() { get /trials | jq -r --arg s "$1" ".[] | select(.service == \$s) | $2"; }

# Starts from nothing: stops a running demo, and removes what it wrote.
start_fresh() {
  "$DEMO" down >/dev/null 2>&1 || true
  if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
    red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
    exit 1
  fi
  mkdir -p "$RUN_DIR"
  : > "$LOG"
}
