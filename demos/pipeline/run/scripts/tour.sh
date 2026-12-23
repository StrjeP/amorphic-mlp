#!/usr/bin/env bash
# tour.sh: the pipeline demo's second story, "Four teams". It follows on from tour-simple.sh, so it only explains what is
# new: steps combined across teams, and the old way kept until every kind of night has gone well without it. Kept short on
# purpose: what happens, not why. The reasons are in docs/deep-dive.md, with the two nights that go wrong, which this
# leaves out (2026-12-11, not run here, and a late 2026-12-13); docs/guide.md runs both. Simulated nights run from
# 2026-12-10 to 2026-12-31. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour [--no-pause]

Tells the second story, "Four teams", in about two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). See "$DEMO_NAME tour simple" before it. You approve each change by pressing Enter.
--no-pause runs straight through, approving every proposal.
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

# Says who has to agree to a proposal, waits for you, then approves it for them.
approve() {
  local id="$1" owners
  owners="$(get /proposals | jq -r --arg id "$id" '.[] | select(.id == $id) | [.owners[].owner] | join(" ")')"
  expect "$owners" "$2" "the teams who must approve $id"
  run approve "$id"
}
approved() { [[ "$PAUSE" == true ]] && green "  Approved." || green "  Approved (by --no-pause)."; }

ALL="intake cleaning enrichment reporting"

start_fresh

clear 2>/dev/null || true
bold "Pipeline demo: four teams"
echo
para "The same shops, but the job has grown. There are far more orders, and the board now wants its sales by region, so two more teams have joined. Each team checks what it is handed, and three of them keep a copy, in case they have to start again."
echo
para "Each team is being careful. Nobody can see the whole."
echo
dim "New here? See the small version first: $DEMO_NAME tour simple"
pause

bold "1. The job as it is"
printf '  Starting the app (the first time takes longer, while it builds) '
run up
echo "... done"
printf '\n$ %s run 2026-12-10\n' "$DEMO_NAME" >> "$LOG"
r="$(curl -fsS -X POST "$APP_URL/runs?night=2026-12-10")"; echo "$r" >> "$LOG"
expect "$(jq -r '.steps | length' <<<"$r")" 9 "the steps in the job"
echo "    Intake      collects the orders and checks them     keeps a copy"
echo "    Cleaning    takes out orders that were sent twice   checks first, keeps a copy"
echo "    Enrichment  adds each customer's region             checks first, keeps a copy"
echo "    Reporting   adds up each region's sales             checks twice first"
passes="$(jq -r .passes <<<"$r")"; copies="$(jq -r .copies <<<"$r")"
note "Every night, the orders are read $(times "$passes") and copied $(times "$copies")."
pause

bold "2. The system finds a shorter way"
printf '\n$ %s explain\n' "$DEMO_NAME" >> "$LOG"
e="$(get /explain)"; echo "$e" >> "$LOG"
extra="$(jq -r .redundant <<<"$e")"
expect "$extra" 4 "the checks that add nothing"
note "All $extra of those extra checks add nothing: an earlier team has already made sure."
printf '\n$ %s plan\n' "$DEMO_NAME" >> "$LOG"
p="$(get /plan)"; echo "$p" >> "$LOG"
expect "$(jq -r '.plan.bundles[0].parts | length' <<<"$p")" 3 "the steps joined into one"
note "Then it goes further. Cleaning, Enrichment and Reporting each work on one order at a time. So it joins their work into one step, which reads the orders once and keeps no copies."
newpasses="$(jq -r .plan.cost.passes <<<"$p")"; newcopies="$(jq -r .plan.cost.copies <<<"$p")"
note "The orders would be read $(times "$newpasses") and copied $(times "$newcopies"). No team could have planned that alone."
pause

bold "3. The new way earns its place"
run shadow
printf '  A week of nights, with both ways side by side '
run nights 2026-12-12 2026-12-18
echo "... done"
d="$(get /deliveries)"
same="$(jq -r '[.nights[] | select(.match.sameReport)] | length' <<<"$d")"
compared="$(jq -r '[.nights[] | select(.match != null)] | length' <<<"$d")"
expect "$same" "$compared" "nights with the same report"

bold "  The system proposes: use the new way"
note "Evidence: on $same nights out of $compared, the two reports were exactly the same ($(jq -r .trial.needed <<<"$d") in a row are needed)"
pause "Press Enter to approve for all four teams"
approve publish-1.2 "$ALL"
approved
printf '  One more night, to be sure '
run night 2026-12-19
echo "... done"
expect "$(get /inventory | jq -r '.recipes[] | select(.role | startswith("in use")) | .recipe | sub(".*@"; "")')" 1.2 "the version in use"
note "It went well, so the board now gets the new report."
pause

bold "4. The old way stays ready"
note "One good week isn't proof. A Sunday, or the end of a month, can be different. So the old way is kept until each kind of night has gone well without it."
printf '  Eleven more nights '
run nights 2026-12-20 2026-12-30
echo "... done"
printf '\n$ %s inventory\n' "$DEMO_NAME" >> "$LOG"
i="$(get /inventory)"; echo "$i" >> "$LOG"
jq -r '{"daily": "ordinary nights", "weekly": "Sundays", "month-end": "month ends", "quarter-end": "quarter ends"} as $names
  | .fallback.cycles[] | [($names[.cycle] // .cycle), "\(.cleanInARow) went well, \(.hold.clean) needed",
      (if .letGo then "old way not needed" else "old way still kept" end)] | @tsv' <<<"$i" \
  | while IFS=$'\t' read -r kind count then; do printf '    %-16s %-24s %s\n' "$kind" "$count" "$then"; done
pause

bold "5. The old way is switched off"
printf '  31 December: the end of a month, and of a quarter '
run night 2026-12-31
echo "... done"
bold "  The system proposes: switch the old way off"
note "Evidence: every kind of night has now gone well without it"
pause "Press Enter to approve for all four teams"
approve retire-1.1 "$ALL"
approved
bold "  The system proposes: stop keeping two of the copies"
note "Evidence: nothing uses Cleaning's or Enrichment's copy any more"
pause "Press Enter to approve for Cleaning and Enrichment"
approve retire-staging-cleaning cleaning
approve retire-staging-enrichment enrichment
approved
expect "$(get /proposals | jq length)" 0 "nothing left to propose"
expect "$(get /deliveries | jq '[.nights[] | select(.live.state != "met")] | length')" 0 "every report on time and complete"

bold "What just happened"
echo "  Orders read each night:  $(times "$newpasses"), not $(times "$passes")"
echo "  Copies kept:             $newcopies, not $copies"
echo "  Found by the system:     $extra checks that added nothing, and 3 steps to join"
echo "  The board's reports:     $(get /deliveries | jq '[.nights[] | select(.live != null)] | length'), every one complete and on time"
echo "  Approved by:             the teams each change touched, on record with the evidence"
echo
echo "  $DEMO_NAME decisions --short   who approved what"
echo "  $DEMO_NAME down                stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/pipeline/docs/deep-dive.md. Next, a change that is meant to give different figures: $DEMO_NAME tour refunds"
