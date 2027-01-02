#!/usr/bin/env bash
# tour.sh: stories 1 and 2 in one run, narrated in plain words. The reader has taken charge of an
# app whose pricing runs in a Python service, and wants one Java app without a customer ever getting
# a wrong price. Act 1 finds something that nobody had said about the pricing, has a person say it, proves a Java version
# that does it and moves the work to it; act 2 brings it inside the
# app the same way, with one approval for most of it (story 1). Act 3 has the planner find a cheaper way to value an account, proved
# beside the published one and then published (story 2). The governor proposes each move from the
# evidence, the reader approves it, and a steady stream of checked quotes runs throughout, joined by
# checked account reports in act 3. It says what is happening and shows the result: the reasons are in
# docs/deep-dive.md. The detail of each step goes to .run/tour.log.
set -euo pipefail

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8080}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
RUN_DIR="$ENV_DIR/.run"
LOG="$RUN_DIR/tour.log"
PAUSE=true

usage() {
  cat <<EOF
Usage: ./demo tour [--no-pause]

Tells the whole story in about ten minutes (longer the first time, while Docker builds).
You are in charge: act 1 moves the pricing from Python to Java, act 2 brings it inside the app, and
in act 3 the system finds a cheaper way to value an account. The system proposes each move from the
evidence, and you approve it by pressing Enter. In act 2, one approval covers several steps.
--no-pause runs straight through, approving every proposal.
It always starts afresh, clearing away any earlier run. The full output of each step goes to .run/tour.log.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    -h|--help)  usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false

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

# Asks a pricing service directly, bypassing the app.
direct() {
  curl -fsS "$1/convert?amount=$2&from=GBP&to=USD" | jq -r .amount
}

# --- The steady stream of quotes, through both acts ----------------------------------------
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
trap stop_flow EXIT

tally() {
  sleep 2
  awk '{ n[$1]++ } END {
    printf "  Customers so far: %d quotes", n["right"] + n["wrong"]
    if (n["report-right"] + n["report-wrong"] > 0) printf " and %d account reports", n["report-right"] + n["report-wrong"]
    printf ", %d wrong", n["wrong"] + n["report-wrong"]
    if (n["failed"] + n["report-failed"] > 0) printf ", %d not answered", n["failed"] + n["report-failed"]
    printf "\n" }' "$COUNTS"
}

# --- Act 3's stream of account reports -------------------------------------------------------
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


# --- Proposals, in both acts -------------------------------------------------------------
# How a version did on the newest test cases, once it has been sent them: "12 of 12 right", or which it got wrong.
on_newest_cases() {
  local i said
  for ((i = 0; i < 30; i++)); do
    said="$(curl -fsS "$APP_URL/inventory" | jq -r --arg v "$1" '.shown[]? | select(.version == $v and (.spec | endswith("@1.1")))
      | "\(.sent - (.wrong | length)) of \(.sent) right" + (if .wrong == [] then "" else ". Wrong: \(.wrong | join(", "))" end)')"
    [[ -n "$said" ]] && { echo "$said"; return; }
    sleep 1
  done
  echo "hasn't been sent them"
}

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

# Sends quotes until the system has made every step of the move that was approved, and says each step as it is made.
watch_move() {
  local all made=0 n i why
  echo
  printf '\n$ ./demo traffic, until the move is finished\n' >> "$LOG"
  for ((i = 0; i < 40; i++)); do
    all="$(curl -fsS "$APP_URL/decisions" | jq -c '(map(.how == "approved in advance") | rindex(true)) as $from | .[$from + 1:]')"
    n="$(jq '[.[] | select(.how == "as approved in advance")] | length' <<< "$all")"
    while (( made < n )); do
      jq -r --argjson i "$made" '[.[] | select(.how == "as approved in advance")][$i]
        | ((.table | capture("weight: (?<w>[0-9]+)").w) // "100") as $w
        | "  The system lets it answer " + ({"10": "1 customer in 10", "50": "half", "100": "everyone"}[$w] // "\($w)%")
          + ", after " + (.evidence | sub(" answers in a row matched.*"; "") | sub("^right on [^;]*; "; "")) + " matching answers in a row"' <<< "$all"
      made=$((made + 1))
    done
    if [[ "$(jq 'any(.how == "ended")' <<< "$all")" == true ]]; then
      why="$(jq -r 'map(select(.how == "ended"))[0].why' <<< "$all")"
      [[ "$why" == *"the move is finished"* ]] && return
      red "  The system stopped the move: $why"; exit 1
    fi
    "$ENV_DIR/scripts/traffic.sh" --requests 200 >> "$LOG" 2>&1 || { red "  Some quotes failed. See $LOG"; exit 1; }
  done
  red "  The move wasn't finished after 8000 quotes. See $LOG"; exit 1
}

# It always starts afresh: with an earlier run's records, act 3's recipe would already be in use.
if [[ -d "$RUN_DIR" ]]; then
  echo "Clearing up the last run ..."
  "$DEMO" down > /dev/null 2>&1 || { red "./demo down failed. Run it yourself to see why."; exit 1; }
fi
mkdir -p "$RUN_DIR"
: > "$LOG"
# With --no-pause nobody is asked, so what is approved is recorded as the tour's word, and not yours.
export DEMO_APPROVER="${DEMO_APPROVER:-$([[ "$PAUSE" == true ]] && echo you || echo "the tour")}"

clear 2>/dev/null || true
bold "Pricing demo: moving the work"
echo
para "You've just taken charge of an app that quotes prices. The app is in Java, but its prices come from a separate service, because the pricing was already written in Python. You want less to run, so you decide it should be one Java app."
echo
para "Writing the pricing again in Java is fairly easy. Switching to it safely is the hard part."
echo
para "One rule: no customer gets a wrong price. Quotes run all the way through, and every answer is checked."
echo
dim "The first run takes a few minutes longer, while Docker builds."
pause

run step 0
run want java
: > "$COUNTS"
start_flow
printf '\n  Running now: the app and the Python service\n'
tally
pause

# === Act 1: prove the Java ================================================================
echo; bold "Act 1: from Python to Java"
para "The team has written the pricing again in Java. You don't trust it yet, so it is only compared: both are asked for every price, and customers get Python's answer."
run step 1
traffic 1200
bad="$(curl -fsS "$APP_URL/evidence" | jq '[.comparisons[].mismatches] | add // 0')"
served
note "Java gave $bad different prices, and no customer saw them. Take 732.98 GBP:"
python="$(direct http://localhost:8000 732.98)"
java="$(direct http://localhost:8090 732.98)"
printf '    Python says %s   Java says %s\n' "$python" "$java"
note "It comes to exactly half a penny. Java rounds it up, and Python doesn't. Java had passed every test, because nobody had written down which is right."
tally
echo
para "So the system can't tell. Somebody has to say, and that is you. Python being in use doesn't make it right, but it is what your customers and your accounts already have."
if [[ "$PAUSE" == true ]]; then pause "Press Enter to say that Python's answer is right"; fi
run answer 732.98 "$python"
note "Written down, as version 1.1 of what the pricing has to do, with this price as a test. Both are sent the new tests:"
printf '    Python: %s\n' "$(on_newest_cases "pkg:amorphic/pricing-calc@1.0?lang=python")"
printf '    Java:   %s\n' "$(on_newest_cases "pkg:amorphic/pricing-calc@1.0?lang=java")"
note "Python needed no change. Java can go no further until it passes."
echo
para "The team fixes it, as Java 1.1. From here the system proposes each move and shows its evidence. Nothing changes until you approve."
run release
propose_and_approve "compare Java 1.1 instead" asked
traffic 1200
served
checks
tally

propose_and_approve "let Java answer 1 customer in 10, and keep checking it against Python"
traffic 1500
served
checks
tally

propose_and_approve "let Java answer half"
traffic 2500
served
checks
tally

propose_and_approve "let Java answer everyone, and keep checking it"
traffic 1200
served
checks
tally

propose_and_approve "switch Python off"
traffic 200
served
echo "  Running now: the app and the Java service"
tally
pause "Press Enter for act 2"

# === Act 2: bring it inside ===============================================================
echo; bold "Act 2: into the app"
para "Java is still a second program, asked over the network. The same code can run inside the app, so it earns its place there in the same way."
propose_and_approve "restart the app with the Java code inside, and only compare it" redeploy
traffic 1200
served
checks
tally

propose_and_approve "let the code inside the app answer 1 customer in 10, then half, then everyone" whole
watch_move
traffic 1200
served
checks
tally

propose_and_approve "switch the Java service off"
traffic 200
served
echo "  Running now: only the app"
tally

on_newest_cases "pkg:amorphic/pricing-calc@1.1?lang=java" > /dev/null
propose_and_approve "withdraw version 1.0 of what the pricing has to do, the one that didn't say how to round"
note "Nothing that runs needs it, and now nothing new can be built for it."
pause "Press Enter for act 3"

# === Act 3: a better way (story 2) =========================================================
echo; bold "Act 3: the system finds a shortcut"
para "The app also works out what an account is worth, asking for a price for each holding that isn't in dollars."
start_reports
printf '\n$ ./demo report A-2002\n' >> "$LOG"
r="$(curl -fsS "$APP_URL/accounts/A-2002/value?currency=USD" -H "X-Request-Id: tour-act-3")"; echo "$r" >> "$LOG"
# One call to load the holdings, one for each conversion, and one to add them up.
others="$(jq '[.positions[] | select(.convertedBy != null)] | length' <<< "$r")"
calls=$((others + 2))
printf '    A pension fund has %s holdings, %s of them not in dollars: %s USD, in %s calls\n' \
  "$(jq '.positions | length' <<< "$r")" "$others" "$(jq -r .total <<< "$r")" "$calls"
echo
para "The team has added a converter that takes a whole list at once, but nothing uses it. You ask the system for a better way, and it works one out:"
printf '\n$ ./demo plan account-value\n' >> "$LOG"
p="$(curl -fsS -X POST "$APP_URL/planner/plans/account-value")"; echo "$p" >> "$LOG"
[[ "$(jq -r '.plan.steps | length' <<< "$p")" == 3 ]] || { red "  The planner found no 3-step plan. See $LOG"; exit 1; }
note "Load the holdings, convert them all at once, add them up. That is 3 calls, however many holdings there are."
tally

propose_and_approve "compare the new way with the one in use, on every report"
reports 75
recipe_checks
tally

propose_and_approve "use the new way for every account"
reports 10
printf '\n$ ./demo report A-2002\n' >> "$LOG"
r="$(curl -fsS "$APP_URL/accounts/A-2002/value?currency=USD" -H "X-Request-Id: tour-act-3-done")"; echo "$r" >> "$LOG"
[[ "$(jq -r .outcome <<< "$r")" == *account-value@1.1 ]] || { red "  The new way isn't in use. See $LOG"; exit 1; }
printf '    The pension fund: %s USD, in 3 calls\n' "$(jq -r .total <<< "$r")"
tally
stop_reports
stop_flow

# --- Summary -------------------------------------------------------------------------------
printf '\n$ ./demo decisions\n' >> "$LOG"
"$DEMO" decisions > "$RUN_DIR/decisions.txt" 2>&1; cat "$RUN_DIR/decisions.txt" >> "$LOG"
echo; bold "What just happened"
echo "  The pricing moved:   Python service -> Java service -> inside the app"
awk '{ n[$1]++ } END { printf "  Customers got:       %d quotes and %d account reports, %d wrong\n", n["right"] + n["wrong"], n["report-right"] + n["report-wrong"], n["wrong"] + n["report-wrong"] }' "$COUNTS"
echo "  Caught in time:      $bad wrong prices from Java 1.0"
echo "  Now written down:    how half a penny is rounded, with a test for it"
echo "  Found by the system: 3 calls to value the pension fund, not $calls"
curl -fsS "$APP_URL/decisions" | jq -r --arg by "$DEMO_APPROVER" '
  def n(f): map(select(.how | f)) | length;
  "  Approved by:         \($by), \(n(startswith("approved"))) times, once for a whole move of \(n(. == "as approved in advance")) steps",
  "                       Every step is on record, with its evidence"'
echo
printf '  %-28s %s\n' "$DEMO_NAME decisions" "every decision, and why" "$DEMO_NAME picture" "how the system changed shape" "$DEMO_NAME down" "stop, and clear up"
echo
echo "To see why each step works, read the deep dive: demos/pricing/docs/deep-dive.md"
