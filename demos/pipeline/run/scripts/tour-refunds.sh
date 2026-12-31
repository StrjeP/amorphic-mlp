#!/usr/bin/env bash
# tour-refunds.sh: the pipeline demo's third story, "A change on purpose": a fix that is meant to give different figures
# says beforehand what will differ, is held to it, and then corrects the past. It runs December quietly first (`month`),
# so the shorter pipeline is in use, and tells January. Kept short on purpose: what happens, not why. The reasons are in
# docs/deep-dive.md. Simulated nights run to 2027-01-14. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour refunds [--no-pause]

Tells the third story, "A change on purpose", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). See "$DEMO_NAME tour" before it. You approve each change by pressing Enter.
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

# For jq: pounds, to the nearest one, with commas; and a list of amounts added up.
MONEY='def money: "£" + (round | tostring | [match(".{1,3}(?=(.{3})*$)"; "g").string] | join(","));
  def total: map(tonumber) | add;'

start_fresh

clear 2>/dev/null || true
bold "Pipeline demo: a change on purpose"
echo
para "The same four teams. In January the shops start sending refunds in the same files as sales. Every check passes, because a refund looks like any other order. So each refund is added to the sales, when it should be taken off."
echo
para "Until now, a new way had to give the same report as the old one. This time it mustn't."
echo
dim "New here? See the four teams first: $DEMO_NAME tour"
pause

bold "1. A mistake nobody sees"
printf '  Running December first, so we start where the last story ended '
run month
echo "... done"
printf '  The first week with refunds '
run nights 2027-01-04 2027-01-10
echo "... done"
expect "$(get /deliveries | jq '[.nights[] | select(.night >= "2027-01-04" and .live.state == "met")] | length')" 7 "nights that passed every check"
note "Seven reports, and every one passed its checks. Then Reporting notices that sales are too high."
pause

bold "2. The fix says what it will change"
run fix
note "Reporting writes a fix, and says beforehand what will differ: the sales figures, wherever an order is marked as a refund."
printf '  Three nights, with both ways side by side '
run nights 2027-01-11 2027-01-13
echo "... done"
d="$(get /deliveries)"; echo "$d" >> "$LOG"
jq -r "$MONEY"'[.nights[] | select(.night == "2027-01-11") | .match.rows[]]
  | "For 11 January, the old way says \(map(.was.sales) | total | money), and the fix says \(map(.now.sales) | total | money)."' <<<"$d" \
  | while IFS= read -r l; do note "$l"; done
rows="$(jq '[.nights[] | select(.night >= "2027-01-11") | .match.rows[]?] | length' <<<"$d")"
explained="$(jq '[.nights[] | select(.night >= "2027-01-11") | .match.rows[]? | select(.kind | ascii_downcase == "expected")] | length' <<<"$d")"
expect "$((rows - explained))" 1 "figures the fix can't explain"
note "$rows figures differ. The fix explains $explained of them."
pause

bold "3. One figure needs a person"
note "An old till wrote \"yes\" where the others write \"true\". The fix took that refund off too, but it had only said it would for \"true\". So the figure waits for somebody to check it."
bold "  The system asks: is this figure right?"
get /proposals | jq -r "$MONEY"'.[] | select(.id == "sign-off-1.3-2027-01-12") | .evidence[0]
  | capture("^(?<night>[0-9-]+), (?<region>[^:]+): sales was (?<was>[0-9.]+), [0-9.]+ makes it (?<now>[0-9.]+);.*leaving -(?<left>[0-9.]+)$")
  | "Evidence: \(.region), 12 January. It goes from £\(.was) to £\(.now), and £\(.left) of that isn\u0027t explained."' \
  | while IFS= read -r l; do note "$l"; done
pause "Press Enter to say yes, for Reporting"
approve_for sign-off-1.3-2027-01-12 reporting
approved

bold "4. The fix takes over"
bold "  The system proposes: use the fix"
note "Evidence: over 3 nights, nothing differed that wasn't explained or checked"
pause "Press Enter to approve for all four teams"
approve_for publish-1.3 "$ALL"
approved
printf '  One more night, to be sure '
run night 2027-01-14
echo "... done"
expect "$(get /inventory | jq -r '.recipes[] | select(.role | startswith("in use")) | .recipe | sub(".*@"; "")')" 1.3 "the version in use"
note "It went well, so the board now gets the right figures."
pause

bold "5. The past is corrected"
note "Ten nights went out wrong: the week nobody noticed, and the three while the fix was tested. The fix makes the first seven again. It has already made the other three."
printf '  Making the past reports again '
run replay 2027-01-04 2027-01-10
echo "... done"
correct="$(get /proposals | jq -r '.[] | select(.kind == "correct") | .id')"
expect "$(get /proposals | jq '.[] | select(.kind == "correct") | .moves | length')" 10 "nights to correct"
bold "  The system proposes: correct all ten"
note "Evidence: each was compared with the report the board was given, and only refunds differ"
pause "Press Enter to approve for Reporting"
approve_for "$correct" reporting
approved
expect "$(get /proposals | jq length)" 0 "nothing left to propose"

g="$(get /regressions)"
bold "What just happened"
echo "  Sales were too high by:  $(jq -r "$MONEY"'"\((map(.was.sales) | total) - (map(.now.sales) | total) | money), over \(map(.night) | unique | length) nights"' <<<"$g")"
echo "  Every check:             passed, on every one of those nights"
echo "  The fix changed:         $(jq length <<<"$g") figures: $(jq '[.[] | select(.explained == "expected")] | length' <<<"$g") it had explained, and $(jq '[.[] | select(.explained != "expected")] | length' <<<"$g") a person checked"
echo "  Past reports:            corrected, each compared with the old one first"
echo "  Approved by:             ${FOR}the teams each change touched, on record with the evidence"
echo
echo "  $DEMO_NAME decisions --short   who approved what"
echo "  $DEMO_NAME down                stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/pipeline/docs/deep-dive.md. Next, the shops sell books, and somebody else delivers them: $DEMO_NAME tour order"
