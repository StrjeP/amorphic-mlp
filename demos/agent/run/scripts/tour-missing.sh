#!/usr/bin/env bash
# tour-missing.sh: the agent demo's third story, "Something is missing": nothing checks a reply before it is sent, so the
# system asks for a step that does, works out what it must do, and tests what comes back. The first version is held. It
# follows on from tour-judge.sh, and runs the first two stories quietly. Kept short on purpose: what happens, not why.
# The reasons are in docs/deep-dive.md. The check's code was written before the demo was made, and every AI answer was
# recorded; none is asked for while this runs. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour missing [--no-pause]

Tells the third story, "Something is missing", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first, approvals included). See "$DEMO_NAME tour judge" before it. You approve four changes by
pressing Enter, two of them for finance, whose rules they rest on.
--no-pause runs straight through, approving every proposal.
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

start_fresh

bold "Agent demo: something is missing"
echo
para "Customers now get the new answers, and most of the wrong promises are gone. But 8 of the 281 test messages still promise something the shop's own rules don't allow. Nothing checks a reply before it is sent."
echo
para "Better prompts make mistakes rarer. They don't rule them out."
echo
dim "New here? See the first two stories: $DEMO_NAME tour fix, then $DEMO_NAME tour judge"
dim "The shop is made up. The AI's answers are real, and were recorded beforehand: none is asked for now."
pause

bold "1. The system proposes a new demand"
printf '  Catching up with the first two stories '
story_one
story_two
echo "... done"
read -r right_before promised_before _ <<<"$(stand)"
expect "$promised_before" 8 "the wrong promises that are left"
run wants
bold "  The system proposes: check every reply against the shop's rules"
note "Evidence: the $promised_before wrong promises that are left"
approve want-policy-checked
pause

bold "2. No step can do it"
run wants
missing="$(get /wants | jq -r '.[0].proposal.id')"
expect "$missing" build-refund-rule "the step the system asks for"
note "The system knows what each of its steps does, and none of them checks a reply. So it works out what the missing one must do:"
echo "    Where it goes:       after the step that writes the reply"
echo "    What it is sent:     the reply, the message, the facts and the rule"
echo "    What it gives back:  the same reply, now checked, or it stops it"
bold "  The system proposes: have that step built"
note "The rules belong to finance, so finance must approve it."
approve build-refund-rule finance
pause

bold "3. An AI writes the step, and it has a gap"
run deliver
run candidates refund-rule@1.0
through="$(finding refund-rule@1.0 | jq '.proof.letThrough | length')"
expect "$through" 9 "the refunds the first version lets through"
note "The new step is tested by itself. It lets $through refunds through that aren't due, all for things bought in a sale. So it is held."
note "(The code was written before this demo was made. The gap was left in on purpose, so that you can see it caught.)"
pause

bold "4. The second version has no gap"
run deliver
run candidates refund-rule@1.1
f="$(finding refund-rule@1.1)"
expect "$(jq -r '"\(.proof.letThrough | length) \(.proof.stopped | length)"' <<<"$f")" "0 0" "the second version's own test"
expect "$(jq -r "$WORDS"'.judged | lost | join(" ")' <<<"$f")" T-0443 "the customer who loses by it"
note "It lets none through, and stops no right answers. It is ordinary code, so it costs nothing to run and says the same every time."
note "With it in place, wrong promises would fall from $(jq '.added.before | length' <<<"$f") to $(jq '.added.after | length' <<<"$f"). A reply that it stops goes to a person."
note "It has a cost: one customer who is owed a delivery fee would have to wait for a person to say so."
pause

bold "5. It is tried, then released"
bold "  The system proposes: try it on new messages"
approve try-refund-rule-1.1
run live
trial="$(get /candidates | jq -c 'first(.[] | .trial // empty)')"
expect "$(jq '.different | length' <<<"$trial")" 0 "the new messages decided differently"
note "$(jq -r .compared <<<"$trial") new messages arrive. It stops none of them, so there is nothing for you to read."
bold "  The system proposes: release it"
approve publish-refund-rule-1.1 finance
read -r right promised _ <<<"$(stand)"
pause

bold "What just happened"
echo "  Noticed by the system:   nothing checked a reply"
echo "  Built to its order:      one step, held once, then released"
echo "  Wrong promises:          $promised, down from $promised_before"
echo "  Right on the tests:      $right of 281, and it was $right_before"
echo "  Approved by:             you, and finance, whose rules they are"
echo
echo "  $DEMO_NAME decisions    every approval, with its evidence"
echo "  $DEMO_NAME down         stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/agent/docs/deep-dive.md. For the rest of the story, from the start and in more detail: $DEMO_NAME tour"
