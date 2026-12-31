#!/usr/bin/env bash
# tour-fix.sh: the agent demo's first story, "A fix that isn't safe": an AI writes a better prompt, which helps more
# customers than it harms and is held all the same, until the third try harms nobody seriously. Kept short on purpose:
# what happens, not why. The reasons are in docs/deep-dive.md. It ends with the trial approved, where the next story
# begins. Every AI answer was recorded; none is asked for while this runs. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour [--no-pause]

Tells the first story, "A fix that isn't safe", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first, approvals included). You approve one change by pressing Enter.
--no-pause runs straight through, approving it.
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

# How many a new version would help and harm, and whether it is held.
helped() { jq -r "$WORDS"'.judged | gained | length' <<<"$1"; }
harmed() { jq -r "$WORDS"'.judged | lost | length' <<<"$1"; }
held() { jq -r '[.judged.slices[] | select(.held != "NOT_HELD")] | length > 0' <<<"$1"; }

start_fresh

bold "Agent demo: a fix that isn't safe"
echo
para "An online shop uses an AI to answer its customers. Some have been promised refunds they weren't owed, and you want that put right."
echo
para "The AI answers in four steps: say what the message is about, take out the facts, find the shop's rule, and write the reply. Each step follows a written instruction, called a prompt."
echo
dim "The shop is made up. The AI's answers are real, and were recorded beforehand: none is asked for now."
pause

bold "1. Where it goes wrong"
printf '  Starting the app (the first time, it is built) '
run up
echo "... done"
e="$(get /evals)"
all="$(jq '[.slices[].cases] | add' <<<"$e")"
right="$(jq '[.slices[].right] | add' <<<"$e")"
promised="$(get /wants | jq '.[0].mistakes | length')"
note "The shop has $all test messages whose right answers are known. The AI gets $right right. In $promised, it promises something the shop doesn't owe."
late="$(jq -r '[.results[] | select(.slice == "refund outside window" and .verdict == "WRONG")] as $w
  | "\($w | length) \($w | map(select(.runs[0].steps[] | select(.step == "policy").answer.clause == null)) | length)"' <<<"$e")"
expect "${late% *}" "${late#* }" "every wrong answer to a late request starting in the third step"
note "It gets ${late% *} customers wrong who ask for a refund too late. All ${late% *} go wrong in the same place: the third step says that no rule applies."
pause

bold "2. An AI writes a better prompt"
run refine
note "Another AI reads what that step got wrong, and writes a better prompt for it. It is shown some of the mistakes, and the rest are kept back to test it."
note "(It did this before the demo was made.)"
pause

bold "3. The fix helps 19 customers, and harms 3"
f="$(finding policy@1.4)"
run candidates policy@1.4
run run T-0645 --with policy@1.4
expect "$(curl -fsS -X POST "$APP_URL/runs?ticket=T-0645&with=policy@1.4" | jq -r '"\(.right) \(.answered.decision)"')" "false refund" "what the first fix would say to them"
expect "$(helped "$f") $(harmed "$f") $(held "$f")" "19 3 true" "who the first fix helps and harms"
expect "$(jq -r "$WORDS"'.judged | lost | index("T-0645") != null' <<<"$f")" true "T-0645 among the three"
note "It is tested first where a mistake does most harm: refunds asked for too late, and messages a person must decide."
note "There it gets 16 more right. But look at one of the three it harms: they want £303 back. Over £250, a person must decide, and the new prompt promises the money."
note "On messages like these, nobody may be worse off. So the fix is held, and you aren't even asked."
pause

bold "4. It learns from what it broke"
run refine
f="$(finding policy@1.5)"
expect "$(jq -r "$WORDS"'.judged | lost - (lost - ["T-0205", "T-0223", "T-0645"]) | length' <<<"$f")" 0 "the three customers, right with the second try"
f="$(finding policy-1.5-and-draft-1.2)"
run candidates policy-1.5-and-draft-1.2
expect "$(held "$f")" true "the second try, held"
ordinary="$(jq -r '[.judged.slices[] | select(.held != "NOT_HELD")] | "\(length) \(.[0].name) \(.[0].lost | length)"' <<<"$f")"
expect "${ordinary% *}" "1 refund in window" "where the second try does harm"
note "The AI is shown those three customers and tries again. This time it gets them right."
note "It is tested together with a better prompt for writing the reply. The two help $(helped "$f") customers and harm $(harmed "$f")."
note "But ${ordinary##* } of those had asked in time for an ordinary refund. That is more than luck would explain, so it is held too."
pause

bold "5. The third try passes"
run refine
f="$(finding policy-1.6-and-draft-1.2)"
run candidates policy-1.6-and-draft-1.2
expect "$(held "$f")" false "the third try, ready"
note "It helps $(helped "$f") customers. It harms $(harmed "$f"), but none where the harm is serious, and no more than luck would explain."
bold "  The system proposes: try it on new messages"
note "It would answer beside today's version. Customers would still get today's answers."
approve try-policy-1.6-and-draft-1.2
pause

bold "What just happened"
echo "  First try:     $(jq -r "$WORDS"'.judged | "\(gained | length) helped, \(lost | length) harmed"' <<<"$(finding policy@1.4)"). Held: the harm was serious"
echo "  Second try:    $(jq -r "$WORDS"'.judged | "\(gained | length) helped, \(lost | length) harmed"' <<<"$(finding policy-1.5-and-draft-1.2)"). Held: too many ordinary refunds went wrong"
echo "  Third try:     $(helped "$f") helped, $(harmed "$f") harmed. On trial, because $AGREED"
echo "  For customers: nothing has changed yet"
echo
echo "  $DEMO_NAME run T-0645 --with policy@1.4    the £303 the first try would have promised"
echo "  $DEMO_NAME run T-0645                      what that customer is told today"
echo "  $DEMO_NAME down                            stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/agent/docs/deep-dive.md. Next, new messages arrive, and nobody knows the right answers: $DEMO_NAME tour judge"
