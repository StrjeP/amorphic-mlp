#!/usr/bin/env bash
# tour-simple.sh: the pipeline demo's first story, "One check too many". Two teams, three steps, and one step that
# adds nothing: the system finds it, plans the report without it, and proves the new way beside the old one before both
# teams approve. It runs on a small pipeline of its own (run/simple/). Kept short on purpose: what happens, not why.
# Simulated nights run from 2026-11-02 to 2026-11-10. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour simple [--no-pause]

Tells the first story, "One check too many", in about a minute, starting from a fresh run (it stops a running demo and
removes what it wrote first). You approve the change by pressing Enter.
--no-pause runs straight through, approving it for you.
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
command -v jq >/dev/null || { echo "tour: needs jq on the PATH" >&2; exit 1; }

# Stops the tour when the demo didn't do what the next line is about to say it did.
expect() {
  [[ "$1" == "$2" ]] || { red "  That isn't what should have happened: $3 (got $1, not $2). See $LOG"; exit 1; }
}

times() { case "$1" in 1) echo once ;; 2) echo twice ;; *) echo "$1 times" ;; esac; }

start_fresh

clear 2>/dev/null || true
bold "Pipeline demo: one check too many"
echo
para "You've just taken charge of a job that runs every night. Two teams turn the day's orders from six shops into a sales report for the board. Work like this, passed from one step to the next, is called a pipeline."
echo
para "Is every step needed? You could ask both teams. Here, you ask the system."
echo
para "One rule: the board's report must not change by accident."
echo
dim "The nights are simulated, so a week goes by in moments."
pause

bold "1. The job as it is"
printf '  Starting the app (the first time takes longer, while it builds) '
run up simple
echo "... done"
printf '\n$ %s run 2026-11-02\n' "$DEMO_NAME" >> "$LOG"
r="$(curl -fsS -X POST "$APP_URL/runs?night=2026-11-02")"; echo "$r" >> "$LOG"
expect "$(jq -r '[.steps[].step] | join(" ")' <<<"$r")" "collect check-again add-up" "the three steps"
echo "    1  Intake     collects the orders, and checks that nothing is missing"
echo "    2  Reporting  checks again that nothing is missing"
echo "    3  Reporting  adds up each shop's sales"
old="$(jq -r .passes <<<"$r")"
note "Every step reads all of the night's orders, so they are read $(times "$old")."
pause

bold "2. The system finds the extra check"
printf '\n$ %s explain\n' "$DEMO_NAME" >> "$LOG"
e="$(get /explain)"; echo "$e" >> "$LOG"
expect "$(jq -r '[.steps[] | select(.redundant) | .step] | join(" ")' <<<"$e")" "check-again" "the step that adds nothing"
note "Each step says what it needs, and what it makes sure of. The system reads these side by side:"
note "Step 2 adds nothing. Intake has already made sure that nothing is missing."
printf '\n$ %s plan\n' "$DEMO_NAME" >> "$LOG"
p="$(get /plan)"; echo "$p" >> "$LOG"
expect "$(jq -r '.plan.steps | length' <<<"$p")" 2 "the steps in the plan"
note "So it plans the same report without step 2. The orders would be read $(times "$(jq -r .plan.cost.passes <<<"$p")")."
pause

bold "3. Both ways run, side by side"
note "The board still gets the old report. The new one is only compared with it."
run shadow
printf '  A week of nights '
run nights 2026-11-03 2026-11-09
echo "... done"
d="$(get /deliveries)"
same="$(jq -r '[.nights[] | select(.match.sameReport)] | length' <<<"$d")"
compared="$(jq -r '[.nights[] | select(.match != null)] | length' <<<"$d")"
expect "$same" "$compared" "nights with the same report"

bold "  The system proposes: use the new way"
note "Evidence: on $same nights out of $compared, the two reports were exactly the same ($(jq -r .trial.needed <<<"$d") in a row are needed)"
owners="$(get /proposals | jq -r '.[] | select(.id == "publish-1.1") | [.owners[].owner] | join(" ")')"
expect "$owners" "intake reporting" "the teams who must approve"
note "Both teams' work is in this report, so both must agree. You answer for them."
pause "Press Enter to approve for Intake and Reporting"
run approve publish-1.1
[[ "$PAUSE" == true ]] && green "  Approved." || green "  Approved (by --no-pause)."

bold "4. The new way takes over"
printf '  One more night, to be sure '
run night 2026-11-10
echo "... done"
expect "$(get /inventory | jq -r '.recipes[] | select(.role | startswith("in use")) | .recipe | sub(".*@"; "")')" 1.1 "the version in use"
note "It went well, so the board now gets the new report. The old way is kept, in case it is needed."
new="$(get /runs | jq -r '[.[] | select(.outcome | endswith("@1.1"))] | last | .passes')"

bold "What just happened"
echo "  Orders read each night:  $(times "$new"), not $(times "$old")"
echo "  Found by the system:     1 step that added nothing"
echo "  Checked first:           $((same + 1)) nights, and every report the same"
echo "  Approved by:             Intake and Reporting, on record with the evidence"
echo
echo "  $DEMO_NAME decisions --short   who approved what"
echo "  $DEMO_NAME down                stop, and clear up"
echo
para "One extra check costs little. Next, four teams have been adding checks and copies for years: $DEMO_NAME tour"
