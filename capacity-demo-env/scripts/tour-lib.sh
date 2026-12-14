# tour-lib.sh: what the capacity demo's two tours share. Sourced by them, never run.

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8400}}"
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

WORDS='
def mb: (. / 100000 | round) as $t | "\($t / 10 | floor).\($t % 10) MB";
def day: strptime("%Y-%m-%d") | strftime("%e %B %Y") | ltrimstr(" ");
def money: . * 100 | round | if . < 1 then "less than a penny" elif . == 1 then "1 penny" elif . < 100 then "\(.) pence"
  else "£\(. / 100 | floor).\(. % 100 | tostring | if length == 1 then "0" + . else . end)" end;
'

# Runs a demo command with its output in the log. On failure, shows the end of the log and stops.
run() {
  printf '\n$ %s %s\n' "$DEMO_NAME" "$*" >> "$LOG"
  if ! "$DEMO" "$@" >> "$LOG" 2>&1; then
    red "  $DEMO_NAME $* failed. The end of $LOG:"
    tail -15 "$LOG" | sed 's/^/    /'
    exit 1
  fi
}

get() { curl -fsS "$APP_URL$1"; }

# Runs every night up to one, quietly, and says so in a line.
until_night() {
  printf '  Every night runs, up to %s ' "$(jq -rn --arg d "$1" "$WORDS"'$d | day')"
  run until "$1"
  echo "... done"
}

SUMMARY=()
row() { SUMMARY+=("$(printf '  %-3s %-46s %s' "$1" "$2" "$3")"); }
rows() { local r; for r in "${SUMMARY[@]}"; do echo "$r"; done; }

# Stops a running demo, removes what it wrote, and begins a new log.
start_fresh() {
  "$DEMO" down >/dev/null 2>&1 || true
  if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
    red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
    exit 1
  fi
  mkdir -p "$RUN_DIR"
  : > "$LOG"
}
