# tour-lib.sh: what the agent demo's tours share. Sourced by them, never run.

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8300}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
LOG="$RUN_DIR/tour.log"

bold()  { printf '\n\033[1m%s\033[0m\n' "$*"; }
dim()   { printf '\033[2m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
red()   { printf '\033[31m%s\033[0m\n' "$*"; }
para()  { printf '%s\n' "$*" | fold -s -w 100 | sed 's/ *$//'; }
note()  { printf '%s\n' "$*" | fold -s -w 96 | sed -e 's/ *$//' -e '1s/^/  /' -e '2,$s/^/    /'; }
quoted() { fold -s -w 92 | sed -e 's/ *$//' -e 's/^/    | /'; }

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

WORDS='
def said: .decision + (if .clause then ", clause \(.clause)" else ", naming no clause" end);
def thousand: . * 100 | round | "$\(. / 100 | floor).\(. % 100 | tostring | if length == 1 then "0" + . else . end)";
def pounds: . * 100 | round | "£\(. / 100 | floor)" + (if . % 100 == 0 then "" else "." + (. % 100 | tostring | if length == 1 then "0" + . else . end) end);
def lost: [.slices[].lost[]];
def gained: [.slices[].gained[]];
def plural($one; $many): if . == 1 then "1 \($one)" else "\(.) \($many)" end;
'

# One version in the workshop (policy@1.4), or two judged together (policy-1.6-and-draft-1.2), as the governor sees it now.
finding() {
  get /candidates | jq -c --arg v "$1" '[.[] | select(if .together then $v == (.together.versions | map(capture("/(?<n>[^/?@]+)@(?<v>[^?]+)") | "\(.n)-\(.v)") | join("-and-")) else (.candidate | startswith("pkg:support/" + $v)) end)][0]'
}

# How the recipe that answers customers now does on the test tickets.
tally() {
  local e w
  e="$(get /evals)"
  w="$(get /wants)"
  jq -r --argjson wants "$w" --arg label "${1:-Customers now}" "$WORDS"'
    ([.slices[].right] | add) as $right | ([.slices[].cases] | add) as $all
    | ([.results[].runs[0].steps | map(select(.tokens != null)) | length] | max) as $calls
    | ($wants[0].mistakes // [] | length) as $promised
    | "  \($label): \($right) of \($all) test tickets right, \($promised) wrong promises,",
      "    \($calls) calls to an AI for each ticket, \(.dollars * 1000 | thousand) for a thousand tickets."' <<<"$e"
}

# Approves a proposal when the reader says so. Stops if the governor didn't make it.
approve() {
  local id="$1" as="${2:-}" who="" got
  got="$( (get /candidates; get /wants) | jq -rs --arg id "$id" '[.[][] | .proposal // empty | select(.id == $id)] | length')"
  if [[ "$got" == 0 ]]; then
    red "  The governor didn't propose $id. See $LOG"
    "$DEMO" candidates >> "$LOG" 2>&1 || true
    exit 1
  fi
  case "$as" in
    finance) who=" for finance, whose rules they are" ;;
    data) who=" for the data team, whose two steps it uses" ;;
  esac
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve$who"
  else
    dim "  (approved$who: --no-pause approves every proposal)"
  fi
  if [[ -n "$as" ]]; then run approve "$id" --as "$as"; else run approve "$id"; fi
  case "$id" in
    try-*) green "  Approved: it is on trial. Customers still get today's answers." ;;
    publish-*) green "  Approved: it is released. Customers get its answers from now on." ;;
    *) green "  Approved. Customers see no change yet." ;;
  esac
}

# Stops the tour when the demo didn't do what the next line is about to say it did.
expect() {
  [[ "$1" == "$2" ]] || { red "  That isn't what should have happened: $3 (got $1, not $2). See $LOG"; exit 1; }
}

# Stops a running demo, removes what it wrote, and begins a new log. Asks first if somebody approved things in it.
start_fresh() {
  if [[ "$PAUSE" == true && -s "$RUN_DIR/records/decisions.jsonl" ]]; then
    echo "You approved things in this demo before ($(grep -c . "$RUN_DIR/records/decisions.jsonl") so far). The tour starts afresh, and removes them."
    pause "Press Enter to remove them and start"
  fi
  "$DEMO" down >/dev/null 2>&1 || true
  if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
    red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
    exit 1
  fi
  mkdir -p "$RUN_DIR"
  : > "$LOG"
  clear 2>/dev/null || true
}
