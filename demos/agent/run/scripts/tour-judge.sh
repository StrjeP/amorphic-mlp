#!/usr/bin/env bash
# tour-judge.sh: the agent demo's second story, "You are the judge": the new version answers new messages beside today's,
# nobody has worked out the right answers, and where the two differ a person says. It follows on from tour-fix.sh, whose
# story runs quietly first, and ends with the new version released. Kept short on purpose: what happens, not why. The
# reasons are in docs/deep-dive.md. Every AI answer was recorded; none is asked for while this runs. The detail goes to
# .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour judge [--no-pause]

Tells the second story, "You are the judge", in about two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first, approvals included). See "$DEMO_NAME tour fix" before it. You read one customer's message and
say which of two answers is right, and approve one change by pressing Enter.
--no-pause runs straight through, choosing the new answer and approving the change.
No AI is called, and nothing is spent. The full output of each step goes to .run/tour.log.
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

# How customers are answered now: how many right, how many wrong promises, and the cost of a thousand.
stand() {
  jq -r --argjson wants "$(get /wants)" "$WORDS"'"\([.slices[].right] | add) \($wants[0].mistakes // [] | length) \(.dollars * 1000 | thousand)"' <<<"$(get /evals)"
}

start_fresh

bold "Agent demo: you are the judge"
echo
para "The new version has passed its tests, and you agreed to try it. Now new messages arrive. Each is answered twice, by today's version and by the new one. Customers still get today's answers."
echo
para "For the test messages, the right answers were known. For these, they aren't."
echo
dim "New here? See the first story: $DEMO_NAME tour fix"
dim "The shop is made up. The AI's answers are real, and were recorded beforehand: none is asked for now."
pause

bold "1. Most are decided the same"
printf '  Catching up with the first story '
run up
run refine
run refine
run refine
run approve try-policy-1.6-and-draft-1.2
read -r right_before promised_before cost_before <<<"$(stand)"
run live
echo "... done"
trial="$(get /candidates | jq -c 'first(.[] | .trial // empty)')"
same="$(jq -r .same <<<"$trial")"
differ="$(jq -r '[.different[].ticket] | join(" ")' <<<"$trial")"
expect "$differ" "L-002 L-003 L-005 L-012 L-014 L-015 L-019" "the messages the two decide differently"
note "$(jq -r .compared <<<"$trial") new messages arrive. The two versions decide $same the same, so nobody needs to read those."
note "They decide $(wc -w <<<"$differ" | tr -d ' ') differently. Somebody has to say which is right."
pause

bold "2. You read one of them"
note "(A \"clause\" is one of the shop's rules.)"
choose L-005 "The rule: something bought in a sale can be returned within 14 days of delivery. After that there is no refund."
pause

bold "3. One worse answer would end it"
note "If a person says that today's answer was the right one, even once, the trial ends there, however good the tests were."
pause

bold "4. The other six are read too"
read_before L-002=new L-003=new L-012=both L-014=new L-015=new L-019=new
note "The demo's author read them beforehand, so that you don't have to. The new answer is right on five. On the sixth, either would do."
pause

bold "5. You release it"
bold "  The system proposes: give customers the new answers"
note "Evidence: the tests, and a person's reading of all seven that differ"
approve publish-policy-1.6-and-draft-1.2
read -r right promised cost <<<"$(stand)"
pause

bold "What just happened"
echo "  New messages:           $(jq -r .compared <<<"$trial"), of which a person had to read $(wc -w <<<"$differ" | tr -d ' ')"
if [[ "$CHOSE" == old ]]; then
  echo "  Worse than today's:     one, you said. That would have stopped it here"
else
  echo "  Worse than today's:     none. One would have been enough to stop it"
fi
echo "  Right on the tests:     $right of 281, up from $right_before"
echo "  Wrong promises:         $promised, down from $promised_before"
echo "  Cost of a thousand:     $cost, up from $cost_before"
echo
echo "  $DEMO_NAME live L-015    a customer returning two armchairs, for £620"
echo "  $DEMO_NAME down          stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/agent/docs/deep-dive.md. For the rest of the story, from the start and in more detail: $DEMO_NAME tour"
