#!/usr/bin/env bash
# tour.sh: the data pipeline demo's eight panels in one run, narrated in plain words from the reader's side. The
# reader is in charge of a nightly pipeline four teams run one after another; they want it cheaper to run, with no
# team's report ever wrong, and evidence for every change. The planner finds a shorter path from the teams'
# contracts, it is proved in shadow, every team approves, the name moves, the old pipeline is held as a fallback and
# retired; then a fix that is meant to differ earns its way in and corrects the history. Simulated nights run from
# 2026-12-04 to 2027-01-14. The detail goes to .run/tour.log.
set -euo pipefail

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8200}}"
DEMO="$ENV_DIR/demo"
LOG="$RUN_DIR/tour.log"
PAUSE=true

usage() {
  cat <<EOF
Usage: ./demo tour [--no-pause]

Tells the data pipeline demo in eight panels, in about five minutes, starting from a fresh run (it stops a
running demo and removes what it wrote first). You are in charge: the planner finds a shorter pipeline, it is
proved in shadow, and each change waits for the teams it concerns; you approve for them by pressing Enter.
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

bold()  { printf '\n\033[1m%s\033[0m\n' "$*"; }
dim()   { printf '\033[2m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
red()   { printf '\033[31m%s\033[0m\n' "$*"; }
para()  { printf '%s\n' "$*" | fold -s -w 100 | sed 's/ *$//'; }
note()  { printf '%s\n' "$*" | fold -s -w 96 | sed -e 's/ *$//' -e '1s/^/  /' -e '2,$s/^/    /'; }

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

get() { curl -fsS "$APP_URL$1"; }

# Runs every night from one to another, quietly, and says so in a line.
nights() {
  if [[ "$1" == "$2" ]]; then
    printf '  Night %s runs at 02:00 the morning after (simulated) ' "$1"
  else
    printf '  Nights %s to %s run, each at 02:00 the morning after (simulated) ' "$1" "$2"
  fi
  run nights "$1" "$2"
  echo "... done"
}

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

SUMMARY=()
row() { SUMMARY+=("$(printf '  %-3s %-44s %s' "$1" "$2" "$3")"); }

# Shows a proposal in words and approves it when the reader says so, as each owner it concerns.
approve() {
  local id="$1" p owners
  p="$(get /proposals | jq --arg id "$id" '.[] | select(.id == $id)')"
  [[ -n "$p" ]] || { red "  The governor didn't propose $id. See $LOG"; get /proposals >> "$LOG"; exit 1; }
  printf '\n$ ./demo propose\n' >> "$LOG"; "$DEMO" propose >> "$LOG" 2>&1
  bold "  The governor proposes: $2"
  jq -r '.evidence[]' <<<"$p" | sed -e 's#pkg:dataset/daily-sales-report?id=##g' -e 's#pkg:outcome/##g' \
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
    | "  The governor: \(.kind) \(.subject | sub("pkg:outcome/"; "") | sub("pkg:location/"; "")). \(.why)"' \
    | fold -s -w 100 | sed -e 's/ *$//' -e '2,$s/^/    /'
}

"$DEMO" down >/dev/null 2>&1 || true
mkdir -p "$RUN_DIR"
: > "$LOG"

clear 2>/dev/null || true
bold "The data pipeline demo: a narrated tour"
echo
para "You've just taken charge of a nightly data pipeline. Every night four teams turn the day's orders from six shops into the board's daily sales report, one after another: Intake lands the files, Cleaning removes duplicate orders, Enrichment adds each customer's region, and Reporting sums sales by region."
echo
para "Each team was set up to own its part, so each checks the data it is handed before trusting it, and each keeps its own staging copy so it can rerun its part alone. Every team is being sensible with what it can see. Nobody can see the whole."
echo
para "You want it cheaper to run. One rule is not negotiable: the board's report is never wrong, and that has to be shown by evidence, night by night. Every change waits for the teams whose work it touches."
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
note "The night of 2026-12-04: the report covers $(jq -r .regions <<<"$r") regions, delivered by the teams' pipeline in $(jq -r '.steps | length' <<<"$r") steps."
note "It read the whole night's orders $(jq -r .passes <<<"$r") times over and staged $(jq -r .copies <<<"$r") copies of them along the way."
tally
row 1 "the teams' pipeline, 8 passes, 3 copies" "the report is right, and costly"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · The planner reads the contracts"
para "Every team's step has a contract in the catalogue: what it needs, and what it guarantees. The planner reads the pipeline against them, one step after another."
printf '\n$ ./demo explain\n' >> "$LOG"
e="$(get /explain)"; echo "$e" >> "$LOG"
jq -r '.steps[] | select(.redundant) | "\(.owner | (.[:1] | ascii_upcase) + .[1:])'"'"'s \(.step) ensures nothing new: \(.why)."' <<<"$e" \
  | while IFS= read -r line; do note "$line"; done
note "$(jq -r .summary <<<"$e")"
row 2 "4 of the 9 steps add nothing" "found from the contracts, not by a person"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · A shorter path"
printf '\n$ ./demo plan\n' >> "$LOG"
p="$(get /plan)"; echo "$p" >> "$LOG"
note "The planner plans the same report from the contracts, weighed by passes over the data, then staged copies. Nobody drew this plan."
note "Intake stays as it is: the files have to land somewhere, and its check is the first. Then $(jq -r '.plan.bundles[0].parts | if length < 2 then join("") else (.[:-1] | join(", ")) + " and " + .[-1] end' <<<"$p") each work a row at a time, so they become one bundled step: one pass across three teams, nothing staged between them."
note "$(jq -r '"Cost: \(.plan.cost.passes) passes and \(.plan.cost.copies) copy, against \(.recipe.cost.passes) and \(.recipe.cost.copies) today."' <<<"$p")"
row 3 "planned: 2 passes, 1 copy" "the same report, by the contracts"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Proved in shadow"
para "A plan is a promise until it has run. The bundled pipeline goes on trial in shadow: every night it runs beside the teams' pipeline on the same orders and delivers its report to the same name in a shadow environment, which nothing reads. It must meet the published report's expectation (complete, deduplicated, by 06:00) and match the live report, by hash, seven nights running."
run shadow
nights 2026-12-05 2026-12-12
note "On 2026-12-11 a till left the amounts off a few orders. Intake's check stopped both pipelines: no report that night, and nothing wrong reached the board."
d="$(get /deliveries)"
note "$(jq -r '"The bundle\u0027s report matched the live report \([.nights[] | select(.match.sameReport)] | length) nights out of \([.nights[] | select(.match != null)] | length), byte for byte, and carried the same quality facts. It met its expectation \(.trial.metInARow) nights in a row, of \(.trial.needed) needed."' <<<"$d")"
tally
row 4 "teams' pipeline live; the bundle in shadow" "7 nights, the same report"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · Every team agrees, and the name moves"
para "Its happy path proposes publishing it. The bundle replaces steps owned by all four teams, so each team approves, each approval recorded with the evidence it saw. Then it waits for one more night that meets its expectation."
approve publish-1.2 "publish the bundled pipeline (daily-sales-report 1.2)"
before="$(get /decisions | jq length)"
printf '  Night 2026-12-13: the bundle'"'"'s run starts late, at 07:15 '
run night 2026-12-13 --shadow-late
echo "... done"
made_since "$before"
note "At 07:00 there was still no report from the bundle: a breach, found by the absence of a report rather than an error. The wait stops; the live report was delivered on time by the teams' pipeline and is untouched."
approve publish-1.2 "publish the bundled pipeline again, on the evidence up to the late night"
before="$(get /decisions | jq length)"
nights 2026-12-14 2026-12-14
made_since "$before"
note "Publishing moved the report's live name to the data the bundle had already built and the governor had compared. Nothing was recomputed, so what went live is exactly what was proved."
tally
row 5 "the bundle serves, 2 passes, 1 copy" "approved by 4 teams, then one more night"
pause

# --- Panel 6 -------------------------------------------------------------------------------
bold "6 · The old pipeline as a fallback"
para "The teams' pipeline doesn't stop. It swaps places with the bundle: it delivers to shadow now, still compared night by night. Falling back would be the same move in reverse, at once. It is held per cycle: until enough ordinary nights, Sundays, a month end and a quarter end have run clean without needing it (shortened for the demo)."
nights 2026-12-15 2026-12-27
printf '\n$ ./demo inventory\n' >> "$LOG"
i="$(get /inventory)"; echo "$i" >> "$LOG"
jq -r '.fallback.cycles[] | "\(.cycle): \(.cleanInARow) clean in a row, of \(.hold.clean) needed; "
    + (if .letGo then "let go on \(.letGo)" else "still held" end)' <<<"$i" | while IFS= read -r l; do note "$l"; done
note "On nights no cycle needs it, the old pipeline doesn't run at all."
tally
row 6 "the bundle serves; the old one held" "per cycle: nights, Sundays, month and quarter ends"
pause

# --- Panel 7 -------------------------------------------------------------------------------
bold "7 · Staging and the fallback retired"
nights 2026-12-28 2026-12-31
para "The month and the quarter end clean. Every cycle has been proved without the fallback, so the governor proposes retiring the teams' pipeline, to the teams that own it."
approve retire-1.1 "retire the teams' pipeline (daily-sales-report 1.1)"
for id in $(get /proposals | jq -r '.[] | select(.kind == "retire") | .id'); do
  approve "$id" "retire $(sed 's/^retire-//' <<<"$id"), staging nothing still running writes"
done
note "Intake's staging stays: the bundle reads from it. The teams still own their logic; it runs inside the bundle, under their contracts."
tally
row 7 "the bundle alone; 2 stagings retired" "every cycle proved"
pause

# --- Panel 8 -------------------------------------------------------------------------------
bold "8 · A fix that is meant to differ"
para "In January the tills start sending refunds in the same files as sales, and for a week nobody notices: every check passes, since a refund looks like any other order."
nights 2027-01-04 2027-01-10
para "Then Reporting finds its sum counts a refund as a sale: every region's sales are too high. Its fix is meant to change the report, so \"the same report\" is the wrong test. The fix says where it differs instead: refunds are subtracted from sales (the rule refund = true); everything else must agree."
run fix
nights 2027-01-11 2027-01-13
d="$(get /deliveries)"
jq -r '.nights[] | select(.night >= "2027-01-11" and .match.rows != null)
  | "\(.night): \(.match.summary)."' <<<"$d" | while IFS= read -r l; do note "$l"; done
note "On 2027-01-12 one shop's old till wrote \"yes\" for a refund. The fix counts it, as it should, but the rule doesn't account for it, so that row is held for a person to check."
approve sign-off-1.3-2027-01-12 "sign off 2027-01-12's row, with the corrected figures"
approve publish-1.3 "publish the fix (daily-sales-report 1.3)"
before="$(get /decisions | jq length)"
nights 2027-01-14 2027-01-14
made_since "$before"
para "The first week of January went to the board with refunds counted as sales. The fix rebuilds those nights once, in shadow, each compared with what the board was given."
run replay 2027-01-04 2027-01-10
approve "$(get /proposals | jq -r '.[] | select(.kind == "correct") | .id')" "correct the history: move each night's live name to its rebuilt report"
note "Nothing was rebuilt a second time. $(get /regressions | jq length) rows that differed on purpose are now regression cases: a later version must make the same figures from the same nights."
tally
row 8 "the fix serves; history corrected" "differs only as declared, one row signed off"

# --- Summary -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-44s %s\n' "" "What served the board" "What the evidence said"
printf '%s\n' "${SUMMARY[@]}"
echo
para "You started with four teams' pipeline, eight passes over the data and three staged copies, and finished with two passes and one copy. The new shape was found from the teams' contracts, proved night by night in shadow, and put live by moving a name to data already compared. Every team whose work it touched agreed first, the old pipeline stayed on as a fallback until every cycle had proved it unneeded, and a fix that changed the figures on purpose said so, was checked against what it said, and corrected the past."
echo
para "Every decision is on record, with who made it and the evidence it rested on: ./demo decisions. To do each step by hand and read the evidence closely, follow docs/pipeline-guide.md. When you're done: ./demo down"
