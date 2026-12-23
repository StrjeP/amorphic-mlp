#!/usr/bin/env bash
# tour.sh: the data pipeline demo's eight panels in one run, narrated in plain words from the reader's side. The
# reader is in charge of a nightly pipeline four teams run one after another; they want it cheaper to run, with no
# team's report ever wrong, and evidence for every change. The planner finds a shorter path from the teams'
# contracts, it is proved in shadow, every team approves, the name moves, the old pipeline is held as a fallback and
# retired; then a fix that is meant to differ earns its way in and corrects the history. Simulated nights run from
# 2026-12-04 to 2027-01-14. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour [--no-pause]

Tells the data pipeline demo in eight panels, in about five minutes, starting from a fresh run (it stops a
running demo and removes what it wrote first). You are in charge: the system finds a shorter way to make a
nightly report, tries it beside the old one, and waits for each team it concerns; you approve for them by
pressing Enter.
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

# How the live report has fared so far: every night delivered, judged against its expectation.
tally() {
  local d r
  d="$(get /deliveries)"
  r="$(get /runs)"
  jq -r --argjson runs "$r" '
    [.nights[] | select(.live != null)] as $live
    | ($runs | map(select(.failure != null)) | map(.night) | unique | length) as $stopped
    | "The board'"'"'s report so far: \($live | length) night\(if ($live | length) == 1 then "" else "s" end) delivered, \($live | map(select(.live.state == "met")) | length) on time and passing its checks"
      + (if $stopped > 0 then "; \($stopped) night stopped by a check, so nothing wrong was delivered" else "" end) + "."' <<<"$d" \
    | while IFS= read -r l; do note "$l"; done
}

# The app's evidence in plain words. A line it doesn't know is shown as it is; the full text is in the log.
plainly() {
  sed -E \
    -e '/^its latest report is /d' \
    -e 's/^met its expectation ([0-9]+) nights in a row, (.*), of ([0-9]+) needed$/it met its expectation \1 nights in a row, \2 (\3 are needed)/' \
    -e 's/^met its expectation ([0-9]+) nights in a row, and then missed one$/it met its expectation \1 nights in a row, and then missed one/' \
    -e "s/^each night it made exactly the same report as the live one, and passed the same checks$/each night its report was exactly the same as the board's/" \
    -e "s/^each night its report differed from the live one only where it should: ([0-9]+) rows explained by its rule, and ([0-9]+) signed off by a person.*$/its report differed only where it said it would: \1 rows explained by refunds, and \2 checked by a person/" \
    -e 's/^([0-9.]+) has made the live report since (.*)$/version \1 has made the board'"'"'s report since \2/' \
    -e 's/^any night: not needed since ([0-9-]+), after ([0-9]+) .*$/ordinary nights: not needed since \1, after \2 good ones in a row/' \
    -e 's/^Sunday: not needed since ([0-9-]+), after ([0-9]+) .*$/Sundays: not needed since \1, after \2 good ones in a row/' \
    -e 's/^(month|quarter) end: not needed since ([0-9-]+), after .*$/\1 end: not needed since \2, after a good one/' \
    -e 's/^no recipe still running \([^)]*\) keeps a copy there: what ([a-z]+) did is now part of a joined step, which keeps none$/nothing that still runs keeps a copy there: what \1 did is now part of the combined step/' \
    -e 's/differs(: | only where it should: )([0-9]+) rows explained by refund = true/\2 rows differ because of refunds/' \
    -e "s/, 1 row the rule doesn't explain, for a person to sign off/, and 1 differs for a reason the rule doesn't cover/" \
    -e 's/, 1 row signed off by a person/, and 1 was checked by a person/' \
    -e 's/: sales was ([0-9.]+), [0-9.]+ makes it ([0-9.]+); refund = true accounts for -([0-9.]+), leaving -([0-9.]+)$/: sales were \1, and the fix makes them \2. The rule explains \3 of the difference, and not the other \4/'
}

# Shows a proposal in words and approves it when the reader says so, as each owner it concerns.
approve() {
  local id="$1" p owners
  p="$(get /proposals | jq --arg id "$id" '.[] | select(.id == $id)')"
  [[ -n "$p" ]] || { red "  The governor didn't propose $id. See $LOG"; get /proposals >> "$LOG"; exit 1; }
  printf '\n$ ./demo propose\n' >> "$LOG"; "$DEMO" propose >> "$LOG" 2>&1
  bold "  The governor proposes: $2"
  jq -r '.evidence[]' <<<"$p" | sed -e 's#pkg:dataset/daily-sales-report?id=##g' -e 's#pkg:outcome/##g' | plainly \
    | while IFS= read -r e; do note "Evidence: $e"; done
  owners="$(jq -r '[.owners[] | select(.approved == null) | .owner] | if length < 2 then join("") else (.[:-1] | join(", ")) + " and " + .[-1] end' <<<"$p")"
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve as ${owners:-you}"
  else
    dim "  (approved as ${owners:-you}: --no-pause approves every proposal)"
  fi
  run approve "$id"
  green "  Approved by ${owners:-you}, and recorded with the evidence above."
}

# The decisions the governor made on its own since a count, in a line each.
made_since() {
  get /decisions | jq -r --argjson from "$1" '.[$from:][] | select(.by == "governor")
    | ((.why | capture("(?<n>[0-9]{4}-[0-9]{2}-[0-9]{2})").n) // "that night") as $night
    | (.subject | sub("pkg:outcome/"; "") | sub("pkg:location/"; "") | sub("@"; " ")) as $what
    | if .kind == "wait-stopped" then "The governor: not yet. \($night) didn\u0027t meet its expectation. The approvals were given before that, so each team is asked again."
      elif .kind == "publish" then "The governor: \($what) now makes the board\u0027s report. All four teams approved, and \($night) went well."
      else "The governor: \(.kind) \($what). \(.why)" end' \
    | while IFS= read -r l; do note "$l"; done
}

start_fresh

clear 2>/dev/null || true
bold "Reshaping the pipeline: a narrated tour"
echo
para "You've just taken charge of a job that runs every night. Four teams, one after another, turn the day's orders from six shops into a sales report for the board. Intake collects the files. Cleaning takes out orders that were sent twice. Enrichment adds each customer's region. Reporting adds up the sales in each region. A chain of steps like this, each handing its data to the next, is called a pipeline."
echo
para "Each team looks after its own part. So each checks what it is handed before trusting it, and three of them keep a copy, in case they have to do their part again. Every team is being sensible with what it can see. Nobody can see the whole."
echo
para "You want it cheaper to run. One rule is not negotiable: the board's report is never wrong. That has to be shown, night by night, and every change waits for the teams whose work it touches."
echo
dim "Nights are simulated: each runs at 02:00 the morning after, and the report is due by 06:00. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · The pipeline as it is"
printf '  Starting the app (the first time, Gradle builds it) '
run up
echo "... up"
printf '\n$ ./demo run 2026-12-04\n' >> "$LOG"
r="$(curl -fsS -X POST "$APP_URL/runs?night=2026-12-04")"; echo "$r" >> "$LOG"
note "The night of 2026-12-04: the report is made, for $(jq -r .regions <<<"$r") regions, in $(jq -r '.steps | length' <<<"$r") steps."
note "On the way, the whole night's orders were read $(jq -r .passes <<<"$r") times and copied $(jq -r .copies <<<"$r") times."
tally
row 1 "the teams' pipeline: 8 readings, 3 copies" "the report is right, and costly"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · Checks that add nothing"
para "Every step says what it needs and what it guarantees, which is called its contract. The system reads the contracts one after another, and finds checks that can't tell anybody anything new:"
printf '\n$ ./demo explain\n' >> "$LOG"
e="$(get /explain)"; echo "$e" >> "$LOG"
jq -r 'def team: (.[:1] | ascii_upcase) + .[1:];
  .steps[] | select(.redundant) | (.owner | team) as $who
  | ((.why | capture("is already (?<fact>complete|deduplicated), made so by (?<by>[A-Z][a-z]+)")) // null) as $m
  | if $m == null then "\($who)\u0027s \(.step): \(.why)."
    elif $m.fact == "complete" then "\($who) checks that nothing is missing from the orders. \($m.by) has already made sure of that."
    else "\($who) checks that no order is there twice. \($m.by) has already made sure of that." end' <<<"$e" \
  | while IFS= read -r line; do note "$line"; done
note "$(jq -r '"So \([.steps[] | select(.redundant)] | length) of the \(.steps | length) steps add nothing. Nobody had to ask the four teams."' <<<"$e")"
row 2 "4 of the 9 steps add nothing" "found from the contracts, not by a person"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · A shorter way"
printf '\n$ ./demo plan\n' >> "$LOG"
p="$(get /plan)"; echo "$p" >> "$LOG"
[[ "$(jq -r '.plan.bundles[0].parts | length' <<<"$p")" == 3 ]] || { red "  The planner didn't join three steps into one. See $LOG"; exit 1; }
note "The part of the system called the planner works out the cheapest way to the same report: as few readings of the orders as it can, then as few copies. Nobody drew this plan."
note "It leaves out the checks that add nothing. Intake's step stays, because the files have to be collected and checked once. Then three steps from three teams (taking out repeats, adding regions, adding up) each deal with one order at a time. So they can be done together, as one combined step that reads the orders once and keeps no copy."
note "$(jq -r '"The orders would be read \(.plan.cost.passes | if . == 2 then "twice" else "\(.) times" end) and copied \(.plan.cost.copies | if . == 1 then "once" else "\(.) times" end). Today they are read \(.recipe.cost.passes) times and copied \(.recipe.cost.copies) times."' <<<"$p")"
row 3 "planned: 2 readings, 1 copy" "the same report, by the contracts"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Side by side"
para "A plan is only a plan until it has run. So every night the new pipeline runs beside the old one, on the same orders. The board gets the old one's report, and the new one's is only compared. This is called running in shadow."
echo
para "What a report must be, and by when, is called its expectation. This one must have nothing missing and nothing counted twice, and be there by 06:00. The new pipeline must also make exactly the board's report, seven nights in a row."
run shadow
nights 2026-12-05 2026-12-12
note "On 2026-12-11 a till left the amounts off a few orders. Intake's check stopped both pipelines. There was no report that night, which is better than a wrong one."
d="$(get /deliveries)"
note "$(jq -r '"The new report was exactly the board\u0027s report on \([.nights[] | select(.match.sameReport)] | length) nights out of \([.nights[] | select(.match != null)] | length). It has met its expectation \(.trial.metInARow) nights in a row, and \(.trial.needed) are needed."' <<<"$d")"
tally
row 4 "the old one; the new one compared" "7 nights, the same report"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · Every team agrees"
para "The part of the system called the governor reads that evidence, and proposes that the new pipeline takes over. It replaces work owned by all four teams, so all four must approve. Then one more night has to go well."
approve publish-1.2 "let the new pipeline make the board's report (daily-sales-report 1.2)"
before="$(get /decisions | jq length)"
printf '  Night 2026-12-13: the new pipeline starts late, at 07:15 '
run night 2026-12-13 --shadow-late
echo "... done"
made_since "$before"
note "Nothing had failed. The new report just wasn't there, and somebody was expecting it. The board had its report on time all the same, from the old pipeline."
approve publish-1.2 "let the new pipeline take over, now that you know about the late night"
before="$(get /decisions | jq length)"
nights 2026-12-14 2026-12-14
made_since "$before"
note "Nothing was made again. The board's report is a name that points to a file, and now it points to the one the new pipeline had already made. So the board got exactly what had been compared."
tally
row 5 "the new one: 2 readings, 1 copy" "approved by 4 teams, then one more night"
pause

# --- Panel 6 -------------------------------------------------------------------------------
bold "6 · The old pipeline, just in case"
para "The old pipeline doesn't stop yet. The two change places: now the old one is the one compared, and going back to it would take a moment. But one good week isn't proof. A Sunday, a month end or the end of a quarter can each be different. So the old one is kept until enough of each have gone well without it. (The numbers are small here, to keep the demo short.)"
nights 2026-12-15 2026-12-27
printf '\n$ ./demo inventory\n' >> "$LOG"
i="$(get /inventory)"; echo "$i" >> "$LOG"
jq -r '{"daily": "Ordinary nights", "weekly": "Sundays", "month-end": "Month ends", "quarter-end": "Quarter ends"} as $names
  | .fallback.cycles[] | "\($names[.cycle] // .cycle): \(.cleanInARow) gone well in a row, \(.hold.clean) needed. "
    + (if .letGo then "The old pipeline isn\u0027t needed for these since \(.letGo)." else "The old pipeline is still kept for these." end)' <<<"$i" | while IFS= read -r l; do note "$l"; done
note "On a night when it isn't needed, the old pipeline doesn't run at all."
tally
row 6 "the new one; the old one kept" "nights and Sundays have gone well without it"
pause

# --- Panel 7 -------------------------------------------------------------------------------
bold "7 · Switched off"
nights 2026-12-28 2026-12-31
para "The month and the quarter end well. The old pipeline isn't needed for anything now, so the governor asks the teams that own it whether it can go."
approve retire-1.1 "switch the old pipeline off (daily-sales-report 1.1)"
for id in $(get /proposals | jq -r '.[] | select(.kind == "retire") | .id'); do
  approve "$id" "stop keeping $(sed 's/^retire-staging-//' <<<"$id")'s copies, which nothing uses any more"
done
note "Intake's copy stays, because the new pipeline reads from it. The teams still own their work. It is done inside the combined step now, and must still keep to their contracts."
tally
row 7 "the new one alone; 2 copies fewer" "month and quarter ends went well too"
pause

# --- Panel 8 -------------------------------------------------------------------------------
bold "8 · A change that is meant to differ"
para "In January the tills start sending refunds in the same files as sales, and for a week nobody notices: every check passes, because a refund looks like any other order."
nights 2027-01-04 2027-01-10
para "Then Reporting finds that a refund is being counted as a sale, so every region's sales are too high. Its fix is meant to change the report, so \"is it the same?\" is the wrong question. Instead the fix says what will differ, and why: sales, wherever an order is marked refund = true. Anything else that differs is a mistake."
run fix
nights 2027-01-11 2027-01-13
d="$(get /deliveries)"
jq -r '.nights[] | select(.night >= "2027-01-11" and .match.rows != null)
  | "\(.night): \(.match.summary)"' <<<"$d" | plainly | while IFS= read -r l; do note "$l"; done
note "On 2027-01-12 one shop's old till wrote \"yes\" for a refund. The fix takes it off, as it should. But the rule only covers refunds marked \"true\", so that row waits for a person to check it."
approve sign-off-1.3-2027-01-12 "say that the row for 2027-01-12 is right"
approve publish-1.3 "let the fixed pipeline make the board's report (daily-sales-report 1.3)"
before="$(get /decisions | jq length)"
nights 2027-01-14 2027-01-14
made_since "$before"
para "The first week of January went to the board with refunds counted as sales. So the fixed pipeline makes those nights' reports again, and each is compared with the one the board was given."
run replay 2027-01-04 2027-01-10
approve "$(get /proposals | jq -r '.[] | select(.kind == "correct") | .id')" "correct the past: each of those nights now shows the fixed report"
note "The $(get /regressions | jq length) rows that changed on purpose are kept as tests. Any later version must get the same figures for the same nights."
tally
row 8 "the fixed one; the past corrected" "only refunds differ; a person checked one row"

# --- Summary -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-44s %s\n' "" "What made the board's report" "What the evidence said"
printf '%s\n' "${SUMMARY[@]}"
echo
para "You started with a pipeline that read the orders eight times and copied them three times. Now they are read twice and copied once. The system found the shorter way from what each step says it needs and guarantees. It ran beside the old one until the reports had matched, and every team agreed before it took over. The old one stayed until nothing needed it. And when the figures were meant to change, the change said what would differ, and was held to it."
echo
para "Every decision is on record, with who made it and why: $DEMO_NAME decisions --short. To do each step by hand, follow demos/pipeline/docs/guide.md. When you're done: $DEMO_NAME down"
echo
para "There are two more stories about the same shops. $DEMO_NAME tour partners is about depending on people outside: suppliers, a wholesaler and an accountant. $DEMO_NAME tour network is about one shop's late file, and what it means for everything that waits on it."
