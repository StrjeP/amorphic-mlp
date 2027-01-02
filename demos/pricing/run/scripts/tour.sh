#!/usr/bin/env bash
# tour.sh: the pricing demo's first story, "Moving the work". The reader has taken charge of an app whose pricing runs in a
# Python service, and wants one Java app without a customer ever getting a wrong price. Act 1 finds something that nobody
# had said about the pricing, has a person say it, proves a Java version that does it and moves the work to it. Act 2
# brings it inside the app the same way, with one approval for most of it. The second story is tour-shortcut.sh.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour [--no-pause]

Tells the first story, "Moving the work", in about eight minutes (longer the first time, while Docker builds).
You are in charge: act 1 moves the pricing from Python to Java, and act 2 brings it inside the app. The system
proposes each move from the evidence, and you approve it by pressing Enter. In act 2, one approval covers several steps.
--no-pause runs straight through, approving every proposal.
It always starts afresh, clearing away any earlier run. The full output of each step goes to .run/tour.log.
The second story is "$DEMO_NAME tour shortcut".
EOF
}
options "$@"

# Asks a pricing service directly, bypassing the app.
direct() {
  curl -fsS "$1/convert?amount=$2&from=GBP&to=USD" | jq -r .amount
}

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

start_afresh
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

# --- Summary -------------------------------------------------------------------------------
summary
echo "  The pricing moved:   Python service -> Java service -> inside the app"
awk '{ n[$1]++ } END { printf "  Customers got:       %d quotes, %d wrong\n", n["right"] + n["wrong"], n["wrong"] }' "$COUNTS"
echo "  Caught in time:      $bad wrong prices from Java 1.0"
echo "  Now written down:    how half a penny is rounded, with a test for it"
curl -fsS "$APP_URL/decisions" | jq -r --arg by "$DEMO_APPROVER" '
  def n(f): map(select(.how | f)) | length;
  "  Approved by:         \($by), \(n(startswith("approved"))) times, once for a whole move of \(n(. == "as approved in advance")) steps",
  "                       Every step is on record, with its evidence"'
what_next "$DEMO_NAME tour shortcut" "the second story: the system finds a cheaper way"
