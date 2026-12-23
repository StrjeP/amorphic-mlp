#!/usr/bin/env bash
# tour-network.sh: the pipeline demo's sixth story, "One late file": several jobs wait on each other, one shop's file for
# the last night of February is late, and each job works out what that means for itself. February runs quietly first.
# Nothing is proposed: the reader only watches. Kept short on purpose: what happens, not why. The reasons are in
# docs/deep-dive.md. Simulated mornings run to 2027-03-04. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour network [--no-pause]

Tells the sixth story, "One late file", in under two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). Nothing needs your approval: you only watch. --no-pause runs straight through.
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

# One job, as it stands on a morning: its state, and the latest that what it waits for can come.
job() { get "/network?day=$1" | jq -c --arg name "$2" '.nodes[] | select(.name == $name)'; }
state() { job "$1" "$2" | jq -r .state; }
# For jq: a time as a day and an hour.
WHEN='def when: fromdate | strftime("%A %d %B, %H:%M") | sub(" 0"; " ");'
# Everything that came, and was noticed, one morning.
morning() { get /expectations | jq -r --arg day "$1" '.mornings[] | select(.day == $day) | (.came + .noticed)[]'; }

start_fresh

clear 2>/dev/null || true
bold "Pipeline demo: one late file"
echo
para "Several jobs now wait on each other. The nightly report needs a file from every shop. Two monthly jobs need the nights that the report covers: a list of popular books, for a site that ranks them, and the totals an accountant needs to work out the tax."
echo
para "When a file is late, many systems raise the alarm about everything, or say nothing until each job fails in turn. You want each job to hear early, and to work out what it means for itself."
echo
dim "The shops are made up, and played by a separate program. Days are simulated."
pause

bold "1. On Monday, one file is missing"
printf '  Catching up with the shops, to the end of February '
run up
run night 2027-02-01
run books
run popularity agree
run shops
run nights 2027-02-02 2027-02-27
run night 2027-02-28 --without leeds
echo "... done"
expect "$(morning 2027-03-01 | grep -c "^Leeds' file for Sunday 28 February hasn't come")" 1 "Leeds' file noticed missing"
expect "$(state 2027-03-01 daily-sales-report)" chasing "Sunday's report, held"
note "It is Monday 1 March. Leeds hasn't sent its file for Sunday, the last night of February."
note "The system asks Leeds for it, and holds Sunday's report. A late report is better than one with a shop left out."
pause

bold "2. Each job works out what that means"
expect "$(state 2027-03-01 popular-titles), $(state 2027-03-01 vat-worked-out)" "in_danger, waiting" "the two monthly jobs on Monday"
note "Leeds hasn't said when it will come, so the system allows for the worst, which is Thursday."
job 2027-03-01 popular-titles | jq -r "$WHEN"'"Popular books:  can wait until \(.by | when). In danger."' | sed 's/^/  /'
job 2027-03-01 vat-worked-out | jq -r "$WHEN"'"The tax:        can wait until \(.by | when). On track."' | sed 's/^/  /'
note "Neither is due yet, so there is time to do something about it."
pause

bold "3. On Tuesday, Leeds answers"
run mornings 2027-03-02
expect "$(morning 2027-03-02 | grep -c "^word from Leeds, that its file will come by Wednesday 3 March")" 1 "Leeds' answer"
expect "$(state 2027-03-02 popular-titles)" waiting "the popular books on Tuesday"
note "The file will come on Wednesday morning. That is soon enough, so the popular books are out of danger, a day before the file is here."
note "It is only Leeds' word. If Wednesday morning goes by with no file, the danger is back."
pause

bold "4. On Wednesday, the file comes"
run mornings 2027-03-04
expect "$(morning 2027-03-03 | grep -c "^the night of Sunday 28 February was held, and has been run now")" 1 "Sunday's report made"
expect "$(state 2027-03-04 popular-titles)" met "the popular books"
note "Sunday's report is made. The popular books go out on time, with no night missing, and the totals go to the accountant."
pause

bold "What just happened"
echo "  One file was late:       Leeds', by two days"
echo "  The nightly report:      waited for it, and is recorded as late"
echo "  The popular books:       in danger on Monday, safe on Tuesday, out on time"
echo "  The tax:                 never in danger, with weeks to spare"
echo "  Every job heard:         on the first morning"
echo
echo "  $DEMO_NAME picture 2027-02-28 2027-03-04   see it drawn, morning by morning"
echo "  $DEMO_NAME down                            stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/pipeline/docs/deep-dive.md. That is the last story about these shops. In the next demo the steps are done by an AI. From the top of the repository: ./agent-demo tour fix"
