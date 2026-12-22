#!/usr/bin/env bash
# tour.sh: stories 1 and 2 in one run, narrated in plain words. The reader has taken charge of an
# app whose pricing runs in a Python service, and wants one Java app without a customer ever getting
# a wrong price. Act 1 proves a Java version and moves the work to it; act 2 brings it inside the
# app the same way (story 1). Act 3 has the planner find a cheaper way to value an account, proved
# beside the published one and then published (story 2). The governor proposes each move from the
# evidence, the reader approves it, and a steady stream of checked quotes runs throughout, joined by
# checked account reports in act 3. The detail goes to .run/tour.log.
set -euo pipefail

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8080}}"
DEMO="$ENV_DIR/demo"
RUN_DIR="$ENV_DIR/.run"
LOG="$RUN_DIR/tour.log"
PAUSE=true

usage() {
  cat <<EOF
Usage: ./demo tour [--no-pause]

Tells the whole story in about ten minutes (longer the first time, while Docker builds).
You are in charge: act 1 moves the pricing from Python to Java, act 2 brings it inside the app, and
in act 3 the system finds a cheaper way to value an account. The system proposes each move from the
evidence, and you approve it by pressing Enter. --no-pause
runs straight through, approving every proposal.
The full output of each step goes to .run/tour.log.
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
  printf '  Sending %s more customer quotes ' "$n"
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
    | map((.binding == "local") as $l | "\(.address | who($l)) served \((.total * 100 / $all + 0.5) | floor)% (\(.total))")
    | "  Customers were answered by: " + join(", ")'
}

# What the checks found, in words. Prints one line per compared pair.
checks() {
  curl -fsS "$APP_URL/evidence" | jq -r "$SHORT"'
    .comparisons[]
    | ((.instances.served // "") | contains("host=demo-app")) as $si
    | ((.instances.shadow // "") | contains("host=demo-app")) as $hi
    | "  Checks: \(.total) answers from \(.served | who($si)) were compared with \(.shadow | who($hi))."
      + (if .mismatches == 0 then " All of them matched." else " \(.mismatches) disagreed." end)'
}

# Values the sample account through the app. Prints the response.
report() {
  curl -fsS "$APP_URL/accounts/A-1001/value?currency=USD" -H "X-Request-Id: $1"
}

# What the account would have been worth on the shadow's answers: never sent back, so read from the evidence.
# The comparisons finish in the background, so it waits a moment for them.
shadow_total() {
  local v="" i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    v="$(curl -fsS "$APP_URL/evidence" | jq -r --arg id "$1" '.outcomes[]
      | select(.outcome | startswith("pkg:outcome/account-value")) | .lastMismatch
      | select(. != null and .requestId == $id) | .shadow.amount')"
    [[ -n "$v" ]] && break
    sleep 0.3
  done
  echo "${v:-unknown}"
}

# Asks a pricing service directly, bypassing the app.
direct() {
  curl -fsS "$1/convert?amount=$2&from=GBP&to=USD" | jq -r .amount
}

SUMMARY=()
row() { SUMMARY+=("$(printf '  %-12s %-36s %s' "$1" "$2" "$3")"); }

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
  awk '{ n[$1]++ } END { printf "  Quotes so far: %d answered, %d wrong, %d failed\n", n["right"] + n["wrong"], n["wrong"] + 0, n["failed"] + 0
    if (n["report-right"] + n["report-wrong"] + n["report-failed"] > 0)
      printf "  Account reports so far: %d answered, %d wrong, %d failed\n", n["report-right"] + n["report-wrong"], n["report-wrong"] + 0, n["report-failed"] + 0 }' "$COUNTS"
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
  printf '  Valuing accounts %s more times ' "$n"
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
    | "  Checks: \(.total) reports were also valued by the planner'"'"'s recipe."
      + (if .mismatches == 0 then " Every total matched." else " \(.mismatches) totals differed." end),
      (.cost // empty | "  Calls per report, on average: the recipe in use \(.served.calls), the planner'"'"'s \(.against.calls).")'
}


# --- Proposals, in both acts -------------------------------------------------------------
# Asks the governor, says what it proposes in words, and approves it when the reader says so.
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
  bold "  The governor proposes: $plain"
  note "Why: $(jq -r .proposal.why <<< "$raw")"
  # The gate in words, without the instances and addresses compared (they are in the log).
  jq -r '.proposal.gate // empty' <<< "$raw" | sed -e 's/, comparing .*//' -e 's#pkg:outcome/##g' \
    -e 's/^\([0-9]*\) consecutive matches, 0 mismatches (rule needs \([0-9]*\))/\1 answers in a row matched, and none differed (\2 are needed)/' \
    -e 's/(rule needs \([0-9]*\))/(\1 are needed)/' | while read -r g; do note "Evidence: $g"; done
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve"
  else
    dim "  (approved: --no-pause approves every proposal)"
  fi
  if [[ "${2:-}" == redeploy ]]; then
    stop_flow
    note "The customer stream pauses while the app is rebuilt and restarted with the module inside."
    run approve "$id"
    start_flow
  else
    run approve "$id"
  fi
  green "  Approved, applied and recorded."
}

mkdir -p "$RUN_DIR"
: > "$LOG"
export DEMO_APPROVER="${DEMO_APPROVER:-you}"

clear 2>/dev/null || true
bold "Moving the work: a narrated tour"
echo
para "You've just taken charge of an app. It quotes prices, and says what a customer's account is worth. The app is written in Java, but its prices come from a service: a separate program, written in Python, that the app asks over the network. It was built that way so other apps could use it too. Today it costs a network call for every price, and a second program to run and look after. You would like one Java app: simpler, quicker, and cheaper to run."
echo
para "One rule is not negotiable: no customer gets a wrong price. That has to be shown at every step, not hoped for, so nothing is switched over all at once."
echo
para "A steady stream of customer quotes runs through the whole story, and every answer is checked against the right price. The app's code doesn't change at any point: what moves is where the prices come from."
echo
dim "The first run takes a few minutes longer, while Docker builds. The full output is in .run/tour.log."
pause

run step 0
: > "$COUNTS"
start_flow
printf '\n  The starting point:  app -> Python pricing service\n'
tally
row "start" "Python serves everyone" "the starting point"
pause

# === Act 1: prove the Java ================================================================
echo; bold "Act 1: build the Java version and prove it"
para "The team has written the pricing again in Java, and runs it as a service of its own, version 1.0. You don't let it near a customer yet. Every request also goes to Java, the two answers are compared, and only Python's is sent back. This is called running in shadow."
run step 1
traffic 1200
served
checks
bad="$(curl -fsS "$APP_URL/evidence" | jq '[.comparisons[].mismatches] | add // 0')"
echo
note "Java 1.0 got $bad prices wrong. No customer saw them, because only Python's answers were sent back."
note "Here's one, asked directly: 732.98 GBP is exactly 916.225 USD, half a penny."
printf '    Python 1.0 says %s   Java 1.0 says %s\n' "$(direct http://localhost:8000 732.98)" "$(direct http://localhost:8090 732.98)"
note "Python rounds a half to the even digit; Java 1.0 always rounds it up. Java passed its own tests, because none of them hit this case. Comparing the two on customers' own requests found it in seconds."
echo
note "The same bug reaches an account's value. The sample account holds 732.98 GBP, 1000.00 EUR and 250.00 USD. Valuing it takes three steps: load what it holds, convert each holding to USD (the cash needs no conversion), and add them up."
printf '\n$ ./demo report\n' >> "$LOG"
r="$(report tour-step-1)"; echo "$r" >> "$LOG"
printf '    The customer is told %s USD, from Python'"'"'s conversions.\n' "$(jq -r .total <<< "$r")"
printf '    On Java 1.0'"'"'s conversions it would have been %s USD. That total was never sent.\n' "$(shadow_total tour-step-1)"
tally
row "by hand" "Python serves; Java 1.0 checked" "$bad wrong answers caught"
echo
para "The case it caught joins the tests that every version must pass. Java is fixed, as version 1.1. Java 1.0 is marked withdrawn in the catalogue, the list of every version and whether it may be used."
echo
para "From here the system proposes each move. The part that does this is called the governor: it reads what the comparisons found, which is the evidence, and proposes the next move once there is enough of it. Nothing changes until you approve it, and each approval is recorded with its evidence."
propose_and_approve "stop comparing Java 1.0, and compare Java 1.1 instead"
traffic 1200
served
checks
printf '    Java 1.1 says %s for 732.98 GBP, the same as Python.\n' "$(direct http://localhost:8090 732.98)"
tally
row "approved" "Python serves; Java 1.1 checked" "every answer matched"

propose_and_approve "let Java 1.1 answer 1 customer in 10, with every answer still checked against Python"
traffic 1500
served
checks
tally
row "approved" "Java service 10%, Python 90%" "every Java answer matched"

propose_and_approve "raise Java's share to half the customers"
traffic 2500
served
checks
tally
row "approved" "Java service 50%, Python 50%" "every Java answer matched"

propose_and_approve "let Java 1.1 answer everyone, with Python still asked, to check it"
traffic 1200
served
checks
tally
row "approved" "Java service serves everyone" "Python still agrees"

propose_and_approve "switch Python off"
traffic 200
served
echo "  Running now: the app and the Java service. Python is gone."
tally
row "approved" "Java service alone" "Python switched off"
pause "Press Enter for act 2"

# === Act 2: bring it inside ===============================================================
echo; bold "Act 2: bring the module inside the app"
para "Java answers every customer, but still over the network, from a second program. The team wrote the pricing as a module, a piece of code that can also run inside the app itself. The same rule applies: it earns its way in, one step at a time. First the app is rebuilt and restarted with the module inside. The module answers no customer yet: its answers are only compared with the service's."
propose_and_approve "restart the app with the module inside, and compare it with the service" redeploy
traffic 1200
served
checks
tally
row "approved" "Java service; module checked" "every answer matched"

propose_and_approve "let the module inside the app answer 1 customer in 10"
traffic 1500
served
checks
tally
row "approved" "module 10%, service 90%" "every module answer matched"

propose_and_approve "raise the module's share to half the customers"
traffic 2500
served
checks
tally
row "approved" "module 50%, service 50%" "every module answer matched"

propose_and_approve "let the module answer everyone, with the service still asked, to check it"
traffic 1200
served
checks
tally
row "approved" "module serves everyone" "the service still agrees"

propose_and_approve "switch the Java service off"
traffic 200
served
q="$(curl -fsS "$APP_URL/quote?amount=732.98&from=GBP&to=USD")"
printf '    732.98 GBP is %s USD, answered %s\n' "$(jq -r .amount <<< "$q")" \
  "$(jq -r 'if .binding == "local" then "inside the app" else "over the network" end' <<< "$q")"
printf '\n$ ./demo report\n' >> "$LOG"
r="$(report tour-step-4)"; echo "$r" >> "$LOG"
printf '    The sample account is worth %s USD, every conversion made inside the app\n' "$(jq -r .total <<< "$r")"
echo "  Running now: only the app."
tally
row "approved" "module inside the app, alone" "no pricing service left"
pause "Press Enter for act 3"

# === Act 3: a better way (story 2) =========================================================
echo; bold "Act 3: the system finds a cheaper way to value an account"
para "One Java app now. Look at the account report. It follows a recipe, which is a list of steps: load what the account holds, convert each holding that isn't in dollars with a call of its own, and add them up. The pension fund holds 20 things, 17 of them not in dollars, so valuing it takes 19 calls. A steady stream of account reports joins the quotes, and every total is checked too."
start_reports
printf '\n$ ./demo report A-2002\n' >> "$LOG"
r="$(curl -fsS "$APP_URL/accounts/A-2002/value?currency=USD" -H "X-Request-Id: tour-act-3")"; echo "$r" >> "$LOG"
printf '    The pension fund is worth %s USD: %s holdings, %s conversion calls.\n' "$(jq -r .total <<< "$r")" \
  "$(jq '.positions | length' <<< "$r")" "$(jq '[.positions[] | select(.convertedBy != null)] | length' <<< "$r")"
echo
para "When the module came inside, the team also added a batch converter to the app: one call converts a whole list, each amount rounded on its own, just as before. Every step in the catalogue says what it needs and what it gives, which is called its contract. The batch converter has one too, but no recipe uses it."
echo
para "Nobody rewrites the report. You ask the planner, the part of the system that works out a recipe from those contracts and from what is running now."
printf '\n$ ./demo plan account-value\n' >> "$LOG"
p="$(curl -fsS -X POST "$APP_URL/planner/plans/account-value")"; echo "$p" >> "$LOG"
[[ "$(jq -r '.plan.steps | length' <<< "$p")" == 3 ]] || { red "  The planner found no 3-step plan. See $LOG"; exit 1; }
note "The planner's plan: load the holdings, convert them all in one batch, add them up. Three calls, however many holdings an account has."
note "It goes into the workshop, a private catalogue where new work is tried, as $(jq -r '.recipe.address | sub("pkg:outcome/"; "")' <<< "$p"). Only the planner can see it, so no customer can be given its answer yet."
note "It couldn't have been found before act 2: the batch converter only works with the module inside the app."
tally
row "planned" "account report: 19 calls" "the planner found a 3-call plan"

propose_and_approve "run the planner's recipe beside the one in use, on every report, and only compare it"
reports 75
recipe_checks
tally
row "approved" "recipe in use; planner's beside" "same totals, fewer calls"

propose_and_approve "put the planner's recipe into use, for every account"
reports 10
printf '\n$ ./demo report A-2002\n' >> "$LOG"
r="$(curl -fsS "$APP_URL/accounts/A-2002/value?currency=USD" -H "X-Request-Id: tour-act-3-done")"; echo "$r" >> "$LOG"
printf '    The pension fund is worth %s USD, valued by %s: 3 calls.\n' "$(jq -r .total <<< "$r")" \
  "$(jq -r '.outcome | sub("pkg:outcome/"; "")' <<< "$r")"
tally
stop_reports
stop_flow
row "approved" "planner's recipe serves" "3 calls a report, not 19"

# --- Summary -------------------------------------------------------------------------------
echo; bold "What just happened"
printf '  %-12s %-36s %s\n' "You" "Who answered customers" "What the evidence said"
printf '%s\n' "${SUMMARY[@]}"
echo
awk '{ n[$1]++ } END { printf "  Customers: %d quotes and %d account reports answered along the way, %d wrong.\n", n["right"] + n["wrong"], n["report-right"] + n["report-wrong"], n["wrong"] + n["report-wrong"] }' "$COUNTS"
echo
para "You started with an app and a separate Python service, and finished with one Java app: the pricing is a module inside it, with no network call and no second program to run. Then the system found a cheaper way to value an account, from the contracts it already had, and showed that it gave the same totals before anyone was given one. Every move was proposed from evidence and waited for you, the bug was caught before any customer saw it, and the app's code never changed."
echo
para "Every decision is on record, with who made it, why, and the evidence it rested on. Here is the one that restarted the app, and what came of it:"
printf '\n$ ./demo decisions\n' >> "$LOG"
"$DEMO" decisions > "$RUN_DIR/decisions.txt" 2>&1; cat "$RUN_DIR/decisions.txt" >> "$LOG"
# The redeploy: the approval that needed it, and its outcome. Then how many in all.
awk '/^  20/ { show = /approved .*shadow-in-process/ || /redeployed for/ } show' "$RUN_DIR/decisions.txt"
echo "  ... and $(grep -c '^  20' "$RUN_DIR/decisions.txt") in all (./demo decisions shows them)"
echo
para "To do each move by hand, and look closely at the evidence, follow the guide: docs/guide.md. When you're done: ./demo down"
