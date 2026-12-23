#!/usr/bin/env bash
# tour-refunds.sh: the pipeline demo's third story, "A change on purpose": a fix that is meant to give different figures.
# It runs December quietly first (`month`), so the shorter pipeline is in use, then tells January. It was the last
# panel of the four-team tour, and has its wording still. Simulated nights run to 2027-01-14. The detail goes to
# .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour refunds [--no-pause]

Tells the third story, "A change on purpose", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). You approve each proposal by pressing Enter.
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
bold "Pipeline demo: a change on purpose"
echo
para "Four teams make the board's sales report every night. In the last story the system found a shorter way to make it, and proved it by showing that the report didn't change. This time, the report has to change."
echo
dim "The nights are simulated, so weeks go by in moments."
pause

echo
printf '  Starting from the end of the last story: December, quietly '
run month
echo "... done"
echo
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
para "The ten nights from 4 to 13 January went to the board with refunds counted as sales. So the fixed pipeline makes those nights' reports again, and each is compared with the one the board was given."
run replay 2027-01-04 2027-01-10
approve "$(get /proposals | jq -r '.[] | select(.kind == "correct") | .id')" "correct the past: each of those nights now shows the fixed report"
note "The $(get /regressions | jq length) rows that changed on purpose are kept as tests. Any later version must get the same figures for the same nights."

bold "What just happened"
para "The figures were meant to change. So the fix said beforehand what would differ, and was held to it. One row the rule didn't cover was checked by a person, and then the past was corrected too."
echo
echo "  $DEMO_NAME decisions --short   who approved what"
echo "  $DEMO_NAME down                stop, and clear up"
echo
para "Next, the shops sell books, and you depend on people outside: $DEMO_NAME tour partners"
