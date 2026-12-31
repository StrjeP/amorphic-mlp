# tour-lib.sh: what the capacity demo's tours share. Sourced by them, never run.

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

# How the report and the disk have fared so far.
disk_tally() {
  get /nights | jq -r '(map(select(.verdict == "met")) | length) as $met
    | "The report so far: \($met) of \(length) mornings" + (if $met == length then ", none missed." else "." end)' \
    | while IFS= read -r l; do note "$l"; done
  get /disk | jq -r "$WORDS"'(.used * 40 / .size | floor) as $n
    | "  The disk: [" + ("#" * $n // "") + ("." * (40 - $n) // "") + "] \(.used | mb) of \(.size | mb)"'
}

# The id of what is proposed now, which must be of the kind the story expects.
room_proposed() {
  local p
  p="$(get /proposals | jq -c --arg a "$1" '[.[] | select(.action == $a)][0] // empty')"
  if [[ -z "$p" ]]; then
    red "  The governor didn't propose to $1 anything. See $LOG" >&2
    get /proposals >> "$LOG"
    exit 1
  fi
  printf '%s' "$p"
}

# Approves a proposal when the reader says so. Anything after the id goes to approve.
approve_room() {
  local id="$1" who="$2"
  shift 2
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve$who"
  else
    dim "  (approved$who: --no-pause approves every proposal)"
  fi
  run approve "$id" "$@"
  get /decisions | jq -r "$WORDS"'map(select(.standing | not))[-1]
    | "  Approved. Room promised: \(.promised | mb). Room made: \(.made | mb)."' | while IFS= read -r l; do green "$l"; done
}

# Stops the tour when the demo didn't do what the next line is about to say it did.
expect() {
  [[ "$1" == "$2" ]] || { red "  That isn't what should have happened: $3 (got $1, not $2). See $LOG"; exit 1; }
}

# The first story, without a word, up to the approval, and the end of your check: the night you reserved is kept while
# the others are deleted, and then let go, as in the guide.
christmas_approved() {
  run up
  run until 2026-12-03
  run reserve working-copies 2026-11-10 "still checking it"
  run approve delete-working-copies-to-2026-11-26 --always
  run release working-copies 2026-11-10
}

# With --no-pause nobody is asked, so what is approved is recorded as the tour's word, and not yours.
who_approves() { [[ "$PAUSE" == true ]] || export DEMO_APPROVER="${DEMO_APPROVER:-the tour}"; }

# Stops a running demo, removes what it wrote, and begins a new log.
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
