#!/usr/bin/env bash
# tour.sh: the whole story in one run, narrated in plain words.
# Act 1 changes the system's shape under a steady stream of quotes, checking every answer.
# Act 2 hands the reader the system as the team left it: the governor proposes each move
# from the evidence, and the reader approves it. The detail goes to .run/tour.log.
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

Runs the whole story in about ten minutes (longer the first time, while Docker builds the
images). Act 1 changes the system's shape while quotes keep flowing. In act 2 you are in
charge: the governor proposes each move from the evidence, and you approve it by pressing
Enter. --no-pause runs straight through, approving every proposal.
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
  | (({"python":"Python","java":"Java"} | .[$m.l]) // $m.l) + " " + $m.v;'

traffic() {
  local n="$1"
  printf '  Sending %s customer quotes ' "$n"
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
    | map("\(.address | short) \(if .binding == "local" then "(inside the app) " else "" end)served \((.total * 100 / $all + 0.5) | floor)% (\(.total))")
    | "  Customers were answered by: " + join(", ")'
}

# What the checks found, in words. Prints one line per compared pair.
checks() {
  curl -fsS "$APP_URL/evidence" | jq -r "$SHORT"'
    .comparisons[]
    | if .mismatches == 0
      then "  Checks: \(.total) answers from \(.served | short) were compared with \(.shadow | short). All of them matched."
      else "  Checks: \(.total) answers from \(.served | short) were compared with \(.shadow | short). \(.mismatches) disagreed."
      end'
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

# --- The steady stream of quotes for act 1 ------------------------------------------------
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
trap stop_flow EXIT

tally() {
  sleep 2
  awk '{ n[$1]++ } END { printf "  Quotes so far: %d answered, %d wrong, %d failed\n", n["right"] + n["wrong"], n["wrong"] + 0, n["failed"] + 0 }' "$COUNTS"
}

# One change of shape, while the quotes keep flowing: what it is, then the shape after it.
move() {
  local what="$1" picture="$2"; shift 2
  printf '\n  %s\n' "$what"
  run "$@"
  printf '    %s\n' "$picture"
  tally
}

# --- Proposals for act 2 ------------------------------------------------------------------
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
  run approve "$id"
  green "  Approved and applied."
}

mkdir -p "$RUN_DIR"
: > "$LOG"

clear 2>/dev/null || true
bold "The amorphic demo: a narrated tour"
echo
para "You've just taken charge of a system. An app quotes prices and says what a customer's account is worth. It asks for what it wants, a quote or an account's value, and the platform works out the steps, which ask a pricing capability to convert amounts. Today that pricing runs in a separate Python service. The team wants one Java app, simpler to run. The catch: no customer may get a wrong price on the way."
echo
para "First, see what kind of system this is. Its shape can change while it runs: which language does the pricing, where it runs, where the system's own tools run. The app's code stays the same throughout."
echo
dim "The first run builds the Docker images and takes a few minutes longer. The full output is in .run/tour.log."
pause

# === Act 1: the shape changes, the answers keep coming =====================================
echo; bold "Act 1: the shape changes, and the answers keep coming"
para "A steady stream of quotes runs through everything below, and each answer is checked against the right price."
run stage 0
: > "$COUNTS"
flow & FLOW=$!
disown "$FLOW" 2>/dev/null || true
printf '\n  The starting point.\n    app -> Python pricing service\n'
tally
move "A Java version of the pricing starts checking every answer, serving no one." \
  "app -> Python pricing service   (Java checks every answer)" stage 1b
move "Java answers 1 customer in 10." "app -> Python 90%, Java 10%" stage 2
move "Java answers half the customers." "app -> Python 50%, Java 50%" stage 2 --weight 50
move "Java answers everyone, and Python checks it." "app -> Java pricing service   (Python checks every answer)" stage 3
move "Python is switched off." "app -> Java pricing service" stage 3b
move "The system's own tools (the catalogue, the inventory, the governor) move out of the app into services of their own." \
  "app -> Java pricing service; the tools run beside it" tooling remote
move "And back inside the app." "app -> Java pricing service; the tools run inside the app" tooling local
stop_flow
echo
para "Seven changes of shape, none of them a restart, and the app's code never changed. That's what amorphic means here: the system's shape is fluid, while what it does for customers stays the same."
echo
para "But nobody should change a live system that fast. In act 2 it's yours, and each move waits for evidence and for you."
pause

# === Act 2: you're in charge ==============================================================
echo; bold "Act 2: you're in charge"
para "Here is the system as the team left it. Python serves every customer, and a first Java port, 2.0, has been put in the shadow slot: every request also goes to Java 2.0, and the two answers are compared, but only Python's is sent back."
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
row "taken over" "Python serves; Java 2.0 checked" "$bad wrong answers caught"
echo
para "The team turned the caught case into a test, fixed the rounding in Java 2.1, and marked 2.0 withdrawn in the catalogue. From here the governor reads the evidence and proposes each move. Nothing changes until you approve it."
propose_and_approve "take Java 2.0 out of the shadow slot and check Java 2.1 instead"
traffic 1200
served
checks
printf '    Java 2.1 says %s for 732.98 GBP, the same as Python.\n' "$(direct http://localhost:8090 732.98)"
row "approved" "Python serves; Java 2.1 checked" "every answer matched"

propose_and_approve "let Java 2.1 answer 1 customer in 10, still checked against Python"
traffic 1500
served
checks
row "approved" "Java 10%, Python 90%" "every Java answer matched"

propose_and_approve "raise Java's share to half the customers"
traffic 2500
served
checks
row "approved" "Java 50%, Python 50%" "every Java answer matched"

propose_and_approve "make Java 2.1 the champion, serving everyone, with Python checking it"
traffic 1200
served
checks
row "approved" "Java 2.1 serves everyone" "Python still agrees"

propose_and_approve "stop checking against Python, and switch it off"
traffic 200
served
echo "  Running now: the app and the Java service. Python is gone."
row "approved" "Java 2.1 alone" "Python switched off"

echo
para "One move is left: the Java pricing was built as a plain library, so it can run inside the app itself. That needs the app rebuilt, the one step in the whole story that does."
propose_and_approve "rebuild the app with the Java pricing inside it"
traffic 200
served
q="$(curl -fsS "$APP_URL/quote?amount=732.98&from=GBP&to=USD")"
printf '    732.98 GBP is %s USD, answered by %s %s\n' "$(jq -r .amount <<< "$q")" \
  "$(jq -r "$SHORT"' .servedBy | short' <<< "$q")" \
  "$(jq -r 'if .binding == "local" then "inside the app" else "over the network" end' <<< "$q")"
printf '\n$ ./demo report\n' >> "$LOG"
r="$(report tour-stage-4)"; echo "$r" >> "$LOG"
printf '    The sample account is worth %s USD, every conversion made inside the app\n' "$(jq -r .total <<< "$r")"
echo "  Running now: only the app."
row "approved" "Java 2.1 inside the app" "no pricing service left to run"

# --- Summary -------------------------------------------------------------------------------
echo; bold "What just happened"
printf '  %-12s %-36s %s\n' "You" "Who answered customers" "What the evidence said"
printf '%s\n' "${SUMMARY[@]}"
echo
para "You took over a mixed system and left it as one Java app. Each move was proposed from evidence and waited for you. Java was trusted with customers only after it had matched Python on live traffic, and its bug was caught before anyone was charged the wrong amount or told the wrong value. The app's code never changed."
echo
para "To do each move by hand, and look closely at the evidence, follow the guide: docs/guide.md. When you're done: ./demo down"
