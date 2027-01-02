#!/usr/bin/env bash
# tour-lib.sh: what the demo's two tours share (tour.sh and tour-shortcut.sh). Sourced, not run.
# A steady stream of checked quotes, and of account reports where a tour asks for it, runs all the way through. The
# governor proposes each move from the evidence, and the reader approves it. A tour says what is happening and shows the
# result: the reasons are in docs/deep-dive.md. The detail of each step goes to .run/tour.log.

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8080}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
RUN_DIR="$ENV_DIR/.run"
LOG="$RUN_DIR/tour.log"
PAUSE=true

# Reads the options that every tour has. The tour defines usage() first.
options() {
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --no-pause) PAUSE=false; shift ;;
      -h|--help)  usage; exit 0 ;;
      *) usage >&2; exit 1 ;;
    esac
  done
  [[ -t 0 && -t 1 ]] || PAUSE=false
}

bold()  { printf '\033[1m%s\033[0m\n' "$*"; }
dim()   { printf '\033[2m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
red()   { printf '\033[31m%s\033[0m\n' "$*"; }
para()  { printf '%s\n' "$*" | fold -s -w 90; }
note()  { printf "%s\n" "$*" | fold -s -w 86 | sed "s/^/  /"; }

pause() {
  if [[ "$PAUSE" == true ]]; then
    printf '\n'
    read -r -p "${1:-Press Enter to go on} (Ctrl-C to stop) " _
  fi
}

# Runs a demo command with its output in the log. On failure, shows the end of the log and stops.
run() {
  printf '\n$ ./demo %s\n' "$*" >> "$LOG"
  if ! "$DEMO" "$@" >> "$LOG" 2>&1; then
    red "  ./demo $* failed. The end of $LOG:"
    tail -15 "$LOG" | sed 's/^/    /'
    exit 1
  fi
}

# It always starts afresh: with an earlier run's records, what a tour is about to do may have been done already.
start_afresh() {
  if [[ -d "$RUN_DIR" ]]; then
    echo "Clearing up the last run ..."
    "$DEMO" down > /dev/null 2>&1 || { red "./demo down failed. Run it yourself to see why."; exit 1; }
  fi
  mkdir -p "$RUN_DIR"
  : > "$LOG"
  : > "$COUNTS"
  # With --no-pause nobody is asked, so what is approved is recorded as the tour's word, and not yours.
  export DEMO_APPROVER="${DEMO_APPROVER:-$([[ "$PAUSE" == true ]] && echo you || echo "the tour")}"
  clear 2>/dev/null || true
}

# "pkg:amorphic/pricing-calc@1.1?lang=java" -> "Java 1.1". The jq filter, for use inside other filters.
SHORT='def short: capture("@(?<v>[^?]+)\\?lang=(?<l>.*)") as $m
  | (({"python":"Python","java":"Java"} | .[$m.l]) // $m.l) + " " + $m.v;
  def where($inside): if $inside then " inside the app" elif test("lang=java") then " service" else "" end;
  def who($inside): (short) + where($inside);'

traffic() {
  local n="$1"
  printf '  Sending %s quotes ' "$n"
  printf '\n$ ./demo traffic --requests %s\n' "$n" >> "$LOG"
  "$ENV_DIR/scripts/traffic.sh" --requests "$n" >> "$LOG" 2>&1 \
    || { echo; red "  Some quotes failed. See $LOG"; exit 1; }
  echo "... done"
}

# Who answered the customers, as shares of all calls in this step.
served() {
  curl -fsS "$APP_URL/evidence" | jq -r "$SHORT"'
    (.served | map(.total) | add // 0) as $all
    | .served | sort_by(-.total)
    | map((.binding == "local") as $l | "\(.address | who($l)) (\((.total * 100 / $all + 0.5) | floor)%)")
    | "  Answered by: " + join(", ")'
}

# How many answers were compared, and how many differed.
checks() {
  curl -fsS "$APP_URL/evidence" | jq -r '
    .comparisons[] | "  Compared: \(.total) answers, \(if .mismatches == 0 then "none" else .mismatches end) differed"'
}

# --- The steady stream of quotes ----------------------------------------------------------
# Each input with the right answer (rounded half to even, the incumbent's rule), so every answer is checked.
QUOTES=("732.98 GBP USD 916.22" "10.02 GBP USD 12.52" "100 GBP USD 125.00" "1000.00 EUR USD 1050.00"
        "19.99 GBP USD 24.99" "250 GBP EUR 297.50" "12.34 EUR USD 12.96" "50.10 GBP USD 62.62")
COUNTS="$RUN_DIR/tour-counts"
FLOW=""

flow() {
  local q a f t want got
  while :; do
    for q in "${QUOTES[@]}"; do
      read -r a f t want <<< "$q"
      got="$(curl -s -m 5 "$APP_URL/quote?amount=$a&from=$f&to=$t" -H "X-Request-Id: tour-flow" \
        | jq -r '.amount // empty' 2>/dev/null || true)"
      if [[ -z "$got" ]]; then echo failed; elif [[ "$got" == "$want" ]]; then echo right; else echo wrong; fi
    done
  done >> "$COUNTS"
}

stop_flow() { [[ -n "$FLOW" ]] && kill "$FLOW" 2>/dev/null; FLOW=""; }
start_flow() { flow & FLOW=$!; disown "$FLOW" 2>/dev/null || true; }
tally() {
  sleep 2
  awk '{ n[$1]++ } END {
    printf "  Customers so far: %d quotes", n["right"] + n["wrong"]
    if (n["report-right"] + n["report-wrong"] > 0) printf " and %d account reports", n["report-right"] + n["report-wrong"]
    printf ", %d wrong", n["wrong"] + n["report-wrong"]
    if (n["failed"] + n["report-failed"] > 0) printf ", %d not answered", n["failed"] + n["report-failed"]
    printf "\n" }' "$COUNTS"
}

# --- The stream of account reports ----------------------------------------------------------
# Each account with its right total in USD: every holding converted on its own, rounded half to even, then added.
ACCOUNTS=("A-1001 2216.22" "A-2002 978425.67")
REPORTS=""

report_flow() {
  local r acct want got
  while :; do
    for r in "${ACCOUNTS[@]}"; do
      read -r acct want <<< "$r"
      got="$(curl -s -m 5 "$APP_URL/accounts/$acct/value?currency=USD" -H "X-Request-Id: tour-reports" \
        | jq -r '.total // empty' 2>/dev/null || true)"
      if [[ -z "$got" ]]; then echo report-failed; elif [[ "$got" == "$want" ]]; then echo report-right; else echo report-wrong; fi
      sleep 0.05
    done
  done >> "$COUNTS"
}

stop_reports() { [[ -n "$REPORTS" ]] && kill "$REPORTS" 2>/dev/null; REPORTS=""; }
start_reports() { report_flow & REPORTS=$!; disown "$REPORTS" 2>/dev/null || true; }
trap 'stop_flow; stop_reports' EXIT

# Values each account n times, as well as the steady stream. Fails the tour if any report fails.
reports() {
  local n="$1" i r
  printf '  Valuing accounts, %s times each ' "$n"
  for ((i = 0; i < n; i++)); do
    for r in "${ACCOUNTS[@]}"; do
      curl -fsS -o /dev/null "$APP_URL/accounts/${r%% *}/value?currency=USD" \
        || { echo; red "  A report failed. See $LOG"; exit 1; }
    done
  done
  echo "... done"
}

# The evidence comparing the published account report with the planner's recipe beside it, in words.
recipe_checks() {
  sleep 1
  curl -fsS "$APP_URL/evidence" | jq -r '.outcomes[] | select(.against != null)
    | "  Compared: \(.total) reports, \(if .mismatches == 0 then "none" else .mismatches end) differed",
      (.cost // empty | "  Calls per report, on average: \(.served.calls) the old way, \(.against.calls) the new way")'
}

# --- Proposals ----------------------------------------------------------------------------
# Asks the governor, says what it proposes in words, and approves it when the reader says so. $2 is "redeploy" if the
# app restarts for it, "whole" to approve the rest of its move as well, or "asked" to quote what the reader asked for.
propose_and_approve() {
  local plain="$1" raw id
  printf '\n$ ./demo propose\n' >> "$LOG"
  raw="$(curl -fsS -X POST "$APP_URL/governor/proposals")"; echo "$raw" >> "$LOG"
  if [[ "$(jq -r .status <<< "$raw")" != proposed ]]; then
    red "  The governor didn't propose a move: $(jq -r '.reason // (.reasons // [] | join("; ")) // .why' <<< "$raw")"
    exit 1
  fi
  id="$(jq -r .proposal.id <<< "$raw")"
  echo
  bold "  The system proposes: $plain"
  if [[ "${2:-}" == asked ]]; then note "You asked for this: $(jq -r .proposal.asked <<< "$raw" | sed 's/ ([^)]*)$//')"; fi
  # The evidence, without the instances and addresses compared (they are in the log, with the reason).
  jq -r '.proposal.gate // empty' <<< "$raw" | sed -e 's/, comparing .*//' -e 's/ results from .* matched .*, and none/ totals matched, and none/' -e 's/^right on \([0-9]*\) of [0-9]* test cases of [^;]*; /all \1 test cases right, and /' -e 's/^what runs now meets .*/what runs now meets version 1.1/' -e 's/;.*//' \
    | while read -r g; do note "Evidence: $g"; done
  if [[ "${2:-}" == whole ]]; then
    echo
    note "This time you can approve the whole move at once. The system makes each step itself, when it has the evidence for it. If one answer differs, your approval ends and it has to ask again."
  fi
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve$([[ "${2:-}" != whole ]] || echo " the whole move")"
  fi
  if [[ "${2:-}" == redeploy ]]; then
    stop_flow
    note "Quotes pause while the app restarts. This is the only time."
    run approve "$id"
    start_flow
  elif [[ "${2:-}" == whole ]]; then
    run approve "$id" --whole-move
  else
    run approve "$id"
  fi
  green "  Approved$([[ "$PAUSE" == true ]] || echo " (by --no-pause)")."
}

# --- The end ------------------------------------------------------------------------------
# Puts the record of decisions in the log, and begins the summary.
summary() {
  stop_reports
  stop_flow
  printf '\n$ ./demo decisions\n' >> "$LOG"
  "$DEMO" decisions > "$RUN_DIR/decisions.txt" 2>&1; cat "$RUN_DIR/decisions.txt" >> "$LOG"
  echo; bold "What just happened"
}

# What to run next: pairs of a command and what it shows.
what_next() {
  echo
  printf '  %-31s %s\n' "$DEMO_NAME decisions" "every decision, and why" "$DEMO_NAME picture" "how the system changed shape" \
    "$DEMO_NAME down" "stop, and clear up" "$@"
  echo
  echo "To see why each step works, read the deep dive: demos/pricing/docs/deep-dive.md"
}
