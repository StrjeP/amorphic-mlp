#!/usr/bin/env bash
# tour-less.sh: the agent demo's fourth and last story, "The same answers for less": ordinary code takes the place of one
# step, and one smaller AI does the work of two, once its conditions are met and somebody has signed. It follows on from
# tour-missing.sh, and runs the first three stories quietly. Kept short on purpose: what happens, not why. The reasons are
# in docs/deep-dive.md. The guide goes a longer way round, and tries the smaller AI on one step first. Every AI answer was
# recorded; none is asked for while this runs. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour less [--no-pause]

Tells the last story, "The same answers for less", in about two minutes, starting from a fresh run (it stops a running
demo and removes what it wrote first, approvals included). See "$DEMO_NAME tour missing" before it. You approve four
changes and sign twice, by pressing Enter.
--no-pause runs straight through, approving and signing everything.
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

# Puts a signature on record for customers' messages to go to the smaller AI.
sign() {
  if [[ "$PAUSE" == true ]]; then pause "Press Enter to sign for $2"; else dim "  (signed for $2: --no-pause signs)"; fi
  run permit gpt-oss-20b "$1"
  green "  Signed, and on record."
}

# The live tickets that the two versions decide differently.
differing() { get /candidates | jq -r 'first(.[] | .trial // empty) | [.different[].ticket] | join(" ")'; }

start_fresh

bold "Agent demo: the same answers for less"
echo
para "The replies are now good, and each is checked before it is sent. But every message goes to an AI four times, and a thousand of them cost \$1.72."
echo
para "Saving money is a change like any other. Where a mistake would do serious harm, nobody may be worse off. Elsewhere the answers must be as good as before, and no safeguard may be dropped."
echo
dim "New here? The first story is $DEMO_NAME tour"
dim "The shop is made up. The AI's answers are real, and were recorded beforehand: none is asked for now."
pause

bold "1. Ordinary code replaces an AI"
printf '  Catching up with the first three stories '
story_one
read -r right_first promised_first cost_first <<<"$(stand)"
story_two
story_three
echo "... done"
read -r right_before promised_before cost_before <<<"$(stand)"
expect "$cost_before" '$1.72' "the cost of a thousand messages"
f="$(finding policy@1.3)"
expect "$(jq -r "$WORDS"'.judged | "\(gained | length) \(lost | length)"' <<<"$f")" "7 0" "the customers that the code gains and loses"
note "One step finds the shop's rule. Once the facts are known, that is counting days and adding up prices, so it was written again as ordinary code."
note "$(jq -r "$WORDS"'.judged | "It gets \(gained | length) more customers right, and none wrong. A thousand messages would cost \(.cost.after * 1000 | thousand)."' <<<"$f")"
bold "  The system proposes: try the code on new messages"
approve try-policy-1.3
run live
expect "$(differing)" "L-012 L-014 L-019" "the messages that the code decides differently"
read_before L-012=both L-014=new L-019=new
note "They differ on 3 of 21. The demo's author read those beforehand, and none was worse."
bold "  The system proposes: release it"
approve publish-policy-1.3
pause

bold "2. One smaller AI could do two of the steps left"
f="$(finding read@1.1)"
expect "$(jq -r "$WORDS"'.judged | "\(gained | length) \(lost | length)"' <<<"$f")" "6 6" "the customers that the smaller AI gains and loses"
expect "$(jq -r '.added.calls | "\(.before) \(.after)"' <<<"$f")" "3 2" "the calls to an AI for each message"
note "Two steps read the same message. A smaller AI, at about half the price, could do both at once."
note "It isn't better. It gets 6 customers right that are wrong today, and 6 wrong that are right today, none of them where the harm is serious. That is level, and cheaper, so it may go on trial."
note "But there are two conditions. Names and card numbers must be taken out first, and somebody must sign for customers' messages to go to it."
pause

bold "3. The system meets the first condition itself"
expect "$(jq -r '.added.steps | join(" ")' <<<"$f")" "anonymise card-check read policy draft refund-rule" "the steps that the planner chose"
note "It finds two steps that the data team wrote for something else, and works out where they go:"
echo "    1. take out names and card numbers        (data team's)"
echo "    2. look for a card number that was missed (data team's)"
echo "    3. read the message                       the smaller AI"
echo "    4. find the rule                          code"
echo "    5. write the reply                        the AI used today"
echo "    6. check it against the shop's rules      code"
note "The second condition is yours. (With real customers, the agreement would have to be real.)"
sign shadow "a trial"
bold "  The system proposes: try it on new messages"
approve try-read-1.1 data
pause

bold "4. The second step proves its worth"
run live
expect "$(differing)" L-021 "the message that the smaller AI's version decides differently"
note "The two versions differ on 1 of 21. Marta wrote:"
get /live/L-021 | jq -r '.ticket.message' | sed '/^$/d' | quoted
note "She typed her card number with spaces, so the first step missed it. The second step stopped her message before the smaller AI saw it, and a person will answer her."
read_before L-021=new
note "(The demo's author read this one beforehand too, and judged the new answer right.)"
pause

bold "5. You sign again, and release it"
note "Answering customers is a different use from a trial, so it needs its own signature."
sign serve "it to answer customers"
bold "  The system proposes: release it"
approve publish-read-1.1
read -r right promised cost <<<"$(stand)"
expect "$promised_before $promised" "2 2" "the wrong promises before and after"
expect "$(get /wants | jq -r '[.[0].mistakes[].ticket] | join(" ")')" "T-0139 T-0305" "the customers who still get a wrong promise"
pause

bold "What just happened"
echo "  Calls to an AI:         2 for each message, down from 4"
echo "  Cost of a thousand:     $cost, down from $cost_before"
echo "  Right on the tests:     $right of 281, up from $right_before"
echo "  Wrong promises:         $promised, the same number, but for two other customers"
echo "  Safeguards dropped:     none, and two were added"
bold "Since you took charge"
echo "  Right on the tests:     $right of 281, up from $right_first"
echo "  Wrong promises:         $promised, down from $promised_first"
echo "  Cost of a thousand:     $cost, down from $cost_first"
echo
echo "  $DEMO_NAME decisions   everything you approved and signed, with its evidence"
echo "  $DEMO_NAME down        stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/agent/docs/deep-dive.md. That is the last story about this shop. In the next demo, a disk is slowly filling up. From the top of the repository: ./capacity-demo tour"
