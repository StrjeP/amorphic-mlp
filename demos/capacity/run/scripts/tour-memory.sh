#!/usr/bin/env bash
# tour-memory.sh: the capacity demo's third and last story, "A leaner program": a program needs more memory every night,
# so another version of it, which needs far less, runs beside it for a week and takes over once its reports have matched.
# The first two stories run quietly first, to 13 February 2027. Kept short on purpose: what happens, not why. The reasons,
# and the other way out (a bigger program), are in docs/deep-dive.md. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour memory [--no-pause]

Tells the last story, "A leaner program", in about two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). See "$DEMO_NAME tour ask" before it. You approve two changes by pressing Enter.
--no-pause runs straight through, approving both.
The full output of each step goes to .run/tour.log.
TEXT
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false
command -v jq >/dev/null || { echo "tour: needs jq on the PATH" >&2; exit 1; }

# Approves a change of program, which must be what the system proposes now.
approve_program() {
  expect "$(get /programs | jq -r --arg id "$1" '[.proposals[] | select(.id == $id)] | length')" 1 "whether $1 is proposed"
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve, as you are in charge"
  else
    dim "  (approved, as you are in charge: --no-pause approves every proposal)"
  fi
  run approve "$1"
  green "  $2"
}

start_fresh
clear 2>/dev/null || true
bold "Capacity demo: a leaner program"
echo
para "Marketing now gets a report each morning of what every customer has spent in the last 90 days. The program that makes it reads all 90 days into memory at once. It may use 160 MB, and it works."
echo
para "But twelve more shops have opened. Each night a small old day drops out, and a day three times the size comes in. A disk can be made bigger where it stands. Memory can't be added to a program while it runs, so the program has to be replaced."
echo
dim "New here? The first story is $DEMO_NAME tour"
dim "The shops are made up. The programs are real, and so is the limit: Java stops a program that needs more."
pause

bold "1. The system speaks up"
printf '  Catching up with the first two stories '
christmas_approved
run until 2027-02-13
run approve move-orders-to-2026-11-15 --always
run answer exports-old --owner finance --what "Old exports. Hardly anyone opens them." --keep "1 year" --quick no
echo "... done"
run start customer-spend
# The memory is measured from a real program, so the night it speaks up can be a day or so either side of 8 March.
printf '  Every night runs, until it does '
for SPOKE in 2027-03-06 2027-03-07 2027-03-08 2027-03-09 2027-03-10; do
  run until "$SPOKE"
  asked="$(get /programs | jq '[.proposals[] | select(.id == "try-leaner-program")] | length')"
  [[ "$asked" == 0 ]] || break
done
echo "... done"
expect "$asked" 1 "whether it had spoken up by 10 March"
f="$(get /memory)"
echo "$f" >> "$LOG"
AHEAD="$(jq -r .now.nights <<<"$f")"
jq -r "$WORDS"'.now.limit as $size
  | def bar($mark): ([., $size] | min) * 40 / $size | floor | $mark * .;
  (.measured | [.[0], .[7], .[14], .[-1]][] | "    \(.night)  |\(.used | bar("#"))  \(.used | mb)"),
  (.ahead | [.[6], .[13], .[-1]][] | "    \(.night)  |\(.used | bar("-"))  \(.used | mb), forecast")' <<<"$f"
note "The system, on $(jq -rn --arg d "$SPOKE" "$WORDS"'$d | day' | sed 's/ 2027//'): in $AHEAD nights, too little memory will be left to be safe. Soon after that, the program will run out, and there will be no report."
pause

bold "2. It proposes a leaner program"
note "There is another version of the program. It reads one order at a time, and keeps only each customer's total. It should make the same report in far less memory."
note "That is only a claim, so it has to be proved."
bold "  The system proposes: run it beside the one in use for seven nights"
note "Cost: nothing more. Marketing still gets the report from the program they know."
approve_program try-leaner-program "Approved. It is on trial from tonight."
pause

bold "3. The two run side by side"
until_night "$(jq -rn --arg d "$SPOKE" '$d | strptime("%Y-%m-%d") | mktime + 7 * 86400 | strftime("%Y-%m-%d")')"
t="$(get /programs | jq -c '.trial')"
expect "$(jq -r '"\(.matched) \(.needs)"' <<<"$t")" "7 7" "the nights when the two reports were the same"
note "All seven pairs of reports are exactly the same."
echo "    The program in use:   $(jq -r "$WORDS"'.current | mb' <<<"$t") of memory at most"
echo "    The leaner one:       $(jq -r "$WORDS"'.held | mb' <<<"$t")"
pause

bold "4. The leaner one takes over"
bold "  The system proposes: let the leaner program make the report"
note "Evidence: seven nights, and the same report every time"
approve_program switch-to-leaner-program "Approved. It makes the report from tonight, and the other one stops."
pause

bold "5. The night that would have failed"
run until 2027-03-18
# The disk needs the old exports moved about now, as in the second story.
m="$(get /proposals | jq -r '[.[] | select(.action == "move")][0].id // empty')"
[[ -z "$m" ]] || run approve "$m"
until_night 2027-04-30
expect "$(get /nights | jq -r '.[] | select(.night == "2027-04-12") | .customers.verdict')" met "how 12 April went"
note "Left alone, the first program would have run out of memory on 12 April. It was an ordinary night, and the report arrived."
c="$(get /nights | jq -c 'map(select(.customers))')"
expect "$(jq -r 'map(select(.customers.verdict != "met")) | length' <<<"$c")" 0 "the reports that were missed"
pause

now="$(get /memory)"
bold "What just happened"
echo "  Seen coming:            $AHEAD nights ahead"
echo "  Proved first:           7 reports out of 7 the same"
echo "  Memory now:             $(jq -r "$WORDS"'"\(.now.held | mb) of \(.now.limit | mb)"' <<<"$now"), and no longer growing"
echo "  Reports missed:         none, out of $(jq length <<<"$c")"
echo "  Extra cost:             none"
echo
echo "  $DEMO_NAME decisions    everything you approved, with its evidence"
echo "  $DEMO_NAME down         stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/capacity/docs/deep-dive.md. That is the last story about running out of room. In the next demo, a change has to be made by a date. From the top of the repository: ./forced-change-demo tour"
