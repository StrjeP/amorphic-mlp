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

# A short tour's words say what happened, so it stops if something else did.
expect() {
  [[ "$1" == "$2" ]] || { red "  Expected $3 to be $2, and it was $1. The detail is in $LOG"; exit 1; }
}

# The reader approves something in a short tour: what Enter does, the command, and what to say once it is done.
approve() {
  if [[ "$PAUSE" == true ]]; then pause "Press Enter to $1"; else dim "  (approved: --no-pause approves everything)"; fi
  run $2
  green "  $3"
}

# What the first two stories tell, run quietly for a later one.
monday_to_wednesday() {
  run up
  run run 2027-03-01
  run rewrite write
  run rewrite prove
  run rewrite approve
  run rewrite apply checkout
  run run 2027-03-02
  run take-over checkout
  run rewrite apply delivery
  run rewrite apply gift-cards
  run run 2027-03-03
  for service in delivery gift-cards; do
    run replay "$service"
    run take-over "$service"
  done
  run rewrite apply returns
}
thursday() {
  run run 2027-03-04
  run rewrite withdraw returns
  run rewrite write
  run rewrite prove
  run rewrite approve
  run rewrite again
  run case gift-cards 01/04/2027 2027-03-04
  for service in gift-cards returns; do
    run replay "$service"
    run take-over "$service"
  done
}

# Friday, and the two Mondays after it: the risk is accepted for a week, and then the older version is chosen.
friday() {
  run run 2027-03-05
  run choose labels accept 2027-03-12
  run run 2027-03-08
  run run 2027-03-15
  run choose labels older
}

# With --no-pause nobody is asked, so what is approved is recorded as the tour's word, and not yours.
who_approves() {
  [[ "$PAUSE" == true ]] || export DEMO_APPROVER="${DEMO_APPROVER:-the tour}"
  WHO="${DEMO_APPROVER:-you}"
}

# Starts from nothing: stops a running demo, and removes what it wrote.
start_fresh() {
  "$DEMO" down >/dev/null 2>&1 || true
  if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
    red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
    exit 1
  fi
  mkdir -p "$RUN_DIR"
  : > "$LOG"
  who_approves
}
