#!/usr/bin/env bash
# tour.sh: story 1 in one run, narrated in plain words. The reader has taken charge of an app
# whose pricing runs in a Python service, and wants one Java app without a customer ever getting
# a wrong price. Act 1 proves a Java version and moves the work to it; act 2 brings it inside the
# app the same way. The governor proposes each move from the evidence, the reader approves it, and
# a steady stream of checked quotes runs throughout. The detail goes to .run/tour.log.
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

Runs story 1 in about ten minutes (longer the first time, while Docker builds the images).
You are in charge: act 1 proves a Java version of the pricing and moves the work to it, act 2
brings it inside the app. The governor proposes each move from the evidence, and you approve it
by pressing Enter. --no-pause runs straight through, approving every proposal.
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

# "pkg:amorphic/pricing-calc@2.1?lang=java" -> "Java 2.1". The jq filter, for use inside other filters.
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

# Who answered the customers, as shares of all calls in this stage.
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
    | ((.instances.served // "") | startswith("demo-app")) as $si
    | ((.instances.shadow // "") | startswith("demo-app")) as $hi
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
  awk '{ n[$1]++ } END { printf "  Quotes so far: %d answered, %d wrong, %d failed\n", n["right"] + n["wrong"], n["wrong"] + 0, n["failed"] + 0 }' "$COUNTS"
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
  jq -r '.proposal.gate // empty' <<< "$raw" | sed 's/, comparing .*//' | while read -r g; do note "Evidence: $g"; done
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve"
  else
    dim "  (approved: --no-pause approves every proposal)"
  fi
  if [[ "${2:-}" == redeploy ]]; then
    stop_flow
    note "The customer stream pauses while the app is redeployed with the module inside."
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
bold "The amorphic demo: a narrated tour"
echo
para "You've just taken charge of an app. It quotes prices and says what a customer's account is worth, and the pricing runs in a separate Python web service, built that way so a common capability could be shared. Today it costs a network call on every price, and a second system to run and maintain. The vision is one Java app: simpler, cheaper to run, quicker."
echo
para "One rule is not negotiable: no customer gets a wrong price. And it has to be shown, step by step, not hoped for. No big-bang release."
echo
para "A steady stream of customer quotes runs through the whole story, and every answer is checked against the right price. The app's code doesn't change at any point: what moves is where the pricing runs."
echo
dim "The first run builds the Docker images and takes a few minutes longer. The full output is in .run/tour.log."
pause

run stage 0
: > "$COUNTS"
start_flow
printf '\n  The starting point:  app -> Python pricing service\n'
tally
row "start" "Python serves everyone" "the baseline"
pause

# === Act 1: prove the Java ================================================================
echo; bold "Act 1: build the Java version and prove it"
para "The team has written the pricing as a Java module and wrapped it as a web service, version 2.0. You don't let it near a customer yet. You put it in the shadow slot: every request also goes to Java, the two answers are compared, and only Python's is sent back."
run stage 1
traffic 1200
served
checks
bad="$(curl -fsS "$APP_URL/evidence" | jq '[.comparisons[].mismatches] | add // 0')"
echo
note "Java 2.0 got $bad prices wrong. No customer saw them, because only Python's answers were sent back."
note "Here's one, asked directly: 732.98 GBP is exactly 916.225 USD, half a penny."
printf '    Python 1.0 says %s   Java 2.0 says %s\n' "$(direct http://localhost:8000 732.98)" "$(direct http://localhost:8090 732.98)"
note "Python rounds a half to the even digit; Java 2.0 always rounds it up. Java passed its own tests, because none of them hit this case. Comparing it on live traffic found it in seconds."
echo
note "The same bug reaches an account's value. The sample account holds 732.98 GBP, 1000.00 EUR and 250.00 USD. Valuing it takes three steps: load what it holds, convert each holding to USD (the cash needs no conversion), and add them up."
printf '\n$ ./demo report\n' >> "$LOG"
r="$(report tour-stage-1)"; echo "$r" >> "$LOG"
printf '    The customer is told %s USD, from Python'"'"'s conversions.\n' "$(jq -r .total <<< "$r")"
printf '    On Java 2.0'"'"'s conversions it would have been %s USD. That total was never sent.\n' "$(shadow_total tour-stage-1)"
tally
row "by hand" "Python serves; Java 2.0 checked" "$bad wrong answers caught"
echo
para "The caught case goes into the specification: the shared test cases gain it, and a regression test expects Python's answer. Java is fixed and rebuilt as 2.1, and 2.0 is marked withdrawn in the catalogue, the list of every version and whether it may be used. From here the governor reads the evidence and proposes each move. Nothing changes until you approve it, and each approval is recorded with its evidence."
propose_and_approve "take Java 2.0 out of the shadow slot and check Java 2.1 instead"
traffic 1200
served
checks
printf '    Java 2.1 says %s for 732.98 GBP, the same as Python.\n' "$(direct http://localhost:8090 732.98)"
tally
row "approved" "Python serves; Java 2.1 checked" "every answer matched"

propose_and_approve "accept Java 2.1: let it answer 1 customer in 10, still checked against Python"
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

propose_and_approve "make Java 2.1 the champion, serving everyone, with Python checking it"
traffic 1200
served
checks
tally
row "approved" "Java service serves everyone" "Python still agrees"

propose_and_approve "retire Python"
traffic 200
served
echo "  Running now: the app and the Java service. Python is gone."
tally
row "approved" "Java service alone" "Python retired"
pause "Press Enter for act 2"

# === Act 2: bring it inside ===============================================================
echo; bold "Act 2: bring the module inside the app"
para "Java serves every customer, but still over the network, from a second system. The module was built as a plain library, so it can run inside the app itself. The same rule applies: it earns its way in, one step at a time. First the app is redeployed with the module inside, unused: it only checks the service's answers."
propose_and_approve "redeploy the app with the module inside, and compare it with the service" redeploy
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

propose_and_approve "make the module the champion, with the service checking it"
traffic 1200
served
checks
tally
row "approved" "module serves everyone" "the service still agrees"

propose_and_approve "retire the Java service"
traffic 200
served
q="$(curl -fsS "$APP_URL/quote?amount=732.98&from=GBP&to=USD")"
printf '    732.98 GBP is %s USD, answered %s\n' "$(jq -r .amount <<< "$q")" \
  "$(jq -r 'if .binding == "local" then "inside the app" else "over the network" end' <<< "$q")"
printf '\n$ ./demo report\n' >> "$LOG"
r="$(report tour-stage-4)"; echo "$r" >> "$LOG"
printf '    The sample account is worth %s USD, every conversion made inside the app\n' "$(jq -r .total <<< "$r")"
echo "  Running now: only the app."
tally
stop_flow
row "approved" "module inside the app, alone" "no pricing service left"

# --- Summary -------------------------------------------------------------------------------
echo; bold "What just happened"
printf '  %-12s %-36s %s\n' "You" "Who answered customers" "What the evidence said"
printf '%s\n' "${SUMMARY[@]}"
echo
awk '{ n[$1]++ } END { printf "  Customers: %d quotes answered along the way, %d wrong.\n", n["right"] + n["wrong"], n["wrong"] + 0 }' "$COUNTS"
echo
para "You started with an app and a separate Python service, and finished with one Java app: the pricing is a module inside it, with no network call and no second system to run. Every move was proposed from evidence and waited for you, the bug was caught before any customer saw it, and the app's code never changed."
echo
para "Every decision is on record, with who made it, why, and the evidence it rested on. Here is the one that redeployed the app, and what came of it:"
printf '\n$ ./demo decisions\n' >> "$LOG"
"$DEMO" decisions > "$RUN_DIR/decisions.txt" 2>&1; cat "$RUN_DIR/decisions.txt" >> "$LOG"
# The redeploy: the approval that needed it, and its outcome. Then how many in all.
awk '/^  20/ { show = /approved .*shadow-in-process/ || /redeployed for/ } show' "$RUN_DIR/decisions.txt"
echo "  ... and $(grep -c '^  20' "$RUN_DIR/decisions.txt") in all (./demo decisions shows them)"
echo
para "To do each move by hand, and look closely at the evidence, follow the guide: docs/guide.md. When you're done: ./demo down"
