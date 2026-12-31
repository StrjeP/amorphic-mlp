# tour-lib.sh: what the pipeline demo's tours share. Sourced by them, never run.

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8200}}"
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

get() { curl -fsS "$APP_URL$1"; }

# With --no-pause nobody is asked, so what is approved is recorded as the tour's word, and not yours.
who_approves() {
  FOR=""
  [[ "$PAUSE" == true ]] && return
  export DEMO_APPROVER="${DEMO_APPROVER:-the tour}"
  FOR="--no-pause, for "
}

# Stops a running demo, removes what it wrote, and begins a new log.
start_fresh() {
  "$DEMO" down >/dev/null 2>&1 || true
  mkdir -p "$RUN_DIR"
  : > "$LOG"
  who_approves
}

# Stops the tour when the demo didn't do what the next line is about to say it did.
expect() {
  [[ "$1" == "$2" ]] || { red "  That isn't what should have happened: $3 (got $1, not $2). See $LOG"; exit 1; }
}

times() { case "$1" in 1) echo once ;; 2) echo twice ;; *) echo "$1 times" ;; esac; }

# Approves a proposal for the teams named, once it has checked that they are the ones who must agree.
approve_for() {
  local id="$1" owners
  owners="$(get /proposals | jq -r --arg id "$id" '.[] | select(.id == $id) | [.owners[].owner] | join(" ")')"
  expect "$owners" "$2" "the teams who must approve $id"
  run approve "$id"
}
approved() { [[ "$PAUSE" == true ]] && green "  Approved." || green "  Approved (by --no-pause)."; }

# The full pipeline's four teams.
ALL="intake cleaning enrichment reporting"

# The stories before the shops sold books, without a word: December's shorter pipeline, and January's refund fix.
act_one() {
  run month
  run nights 2027-01-04 2027-01-10
  run fix
  run nights 2027-01-11 2027-01-13
  run approve sign-off-1.3-2027-01-12
  run approve publish-1.3
  run nights 2027-01-14 2027-01-14
  run replay 2027-01-04 2027-01-10
  run approve "$(get /proposals | jq -r '.[] | select(.kind == "correct") | .id')"
}
