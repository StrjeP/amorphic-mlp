#!/usr/bin/env bash
# tour-caught.sh: the forced change demo's second story, "Caught on Thursday": a patched service that passed every test
# answers real requests differently, the rules that patched it are corrected once, and running them everywhere finds the
# same fault in a service already in use. The first story runs quietly first, to Wednesday 3 March 2027. Kept short on
# purpose: what happens, not why. The reasons are in docs/deep-dive.md. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour caught [--no-pause]

Tells the second story, "Caught on Thursday", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). See "$DEMO_NAME tour" before it. You are asked which of two answers is right, and you
approve three changes by pressing Enter.
--no-pause runs straight through, saying that the old answer is right, and approving everything.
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
clear 2>/dev/null || true
bold "Forced change demo: caught on Thursday"
echo
para "A library has a security hole, and everything that contains it must be patched by Friday. An AI wrote the change once, as two rules, and you approved them. By Wednesday evening, three services are patched and in use."
echo
para "The fourth, returns, decides at the till whether something may be brought back, within 28 days. Its patched version has passed every test. It is still only being compared, and Friday is one day away."
echo
dim "New here? The first story is $DEMO_NAME tour"
dim "The shop and the library are invented. The AI's work is real, and was recorded beforehand: no AI is called."
pause

bold "1. On Thursday the two disagree"
printf '  Catching up with Monday to Wednesday '
run up
run run 2027-03-01
run rewrite write
run rewrite prove
run rewrite approve
run rewrite apply checkout
run run 2027-03-02
run take-over checkout
run rewrite apply delivery
run rewrite apply gift-cards
run run 2027-03-03
for service in delivery gift-cards; do
  run replay "$service"
  run take-over "$service"
done
run rewrite apply returns
echo "... done"
run run 2027-03-04
t="$(get /trials | jq -c '.[] | select(.service == "returns")')"
expect "$(jq -r '.standing | "\(.differs | length) of \(.compared)"' <<<"$t")" "12 of 30" "how many returns answered differently"
note "Thursday's customers come. The old returns and the patched one give different answers to 12 of the day's 30 requests."
note "The system holds the patched one back, however close Friday is. Customers still get the old one's answers."
pause

bold "2. You say which is right"
note "This is the first request that they disagreed on:"
echo
jq -r '.standing.differs[0] | "    The receipt says     \(.request[0])", "    Today is             4 March 2027", "    The old one says     \(.wanted)", "    The patched one      \(.got)"' <<<"$t"
if [[ "$PAUSE" == true ]]; then
  word=""
  while [[ "$word" != old ]]; do
    printf '\n'
    read -r -p "Which is right? (old or patched) " word
    case "$word" in
      old) ;;
      patched) note "Look again: this customer bought something two days ago, on 2 March. The patched one is turning them away." ;;
      *) echo "Type old or patched." ;;
    esac
  done
else
  echo
  dim "  (which is right? answered old)"
fi
echo
run rewrite withdraw returns
note "The old one reads 02/03 as 2 March, two days ago. The patched one reads it as 3 February, which is too long ago. The library's release notes never mentioned the change."
note "The fault is in the rules, so they are withdrawn. Nothing can use them again."
pause

bold "3. The AI corrects the rules"
run rewrite write
note "It was told what the rules had missed. The first rule stays as it was. This is the second one now:"
echo
second="$(show rewrite show | sed -n '/InlineMethodCalls/,$p')"
expect "$(grep -c DAY_FIRST <<<"$second")" 1 "whether the second rule reads the day first"
printf '%s\n' "$second"
echo
note "Dates that people write are now read with the day first. You approved the old rules and not these, so you are asked again."
run rewrite prove
approve "approve the corrected rules" "rewrite approve" "Approved. Your name and the day are on record."
pause

bold "4. The new rules run on all four services"
run rewrite again
again="$(sed -n '/ rewrite again$/,$p' "$LOG")"
expect "$(grep -cE '^  (checkout|delivery) +the same build as before' <<<"$again")" 2 "how many services came out the same"
expect "$(grep -cE '^  (gift-cards +A DIFFERENT BUILD|returns +a different build)' <<<"$again")" 2 "how many services came out different"
echo "    checkout     exactly as it was"
echo "    delivery     exactly as it was"
echo "    returns      different, as you would expect"
red "    gift-cards   DIFFERENT, and it has been in use since Wednesday"
pause

bold "5. Nobody had met that fault yet"
note "Every gift card so far ran out at the end of a month, and 31/03 can only be read one way. So try a card that is good until 01/04/2027:"
run case gift-cards 01/04/2027 2027-03-04
card="$(sed -n '/gift-cards is asked: 01/,$p' "$LOG")"
expect "$(grep -cE '(before the notice|on trial) +accepted|serving now +expired +WRONG' <<<"$card")" 3 "how the three versions of gift-cards answered"
echo
echo "    The one in use       expired"
echo "    The corrected one    accepted"
echo
for service in gift-cards returns; do
  run replay "$service"
  expect "$(trial "$service" '.standing | "\(.compared >= .needed) \(.differs | length)"')" "true 0" "whether $service was compared enough, and the differences"
done
note "Both corrected services are sent the week's requests again. None is answered differently."
approve "let the corrected gift-cards take over" "take-over gift-cards" "The corrected gift-cards is now the one in use."
approve "let the corrected returns take over" "take-over returns" "The corrected returns is now the one in use."
pause

bold "What just happened"
echo "  Caught:                 on Thursday, by real requests"
echo "  Corrected:              once, in the rules"
echo "  Also found:             the same fault in gift-cards"
echo "  Wrong answers given:    none"
echo "  Services patched:       4 of 5, with a day to go"
echo
echo "  $DEMO_NAME rewrite list    both versions of the rules, and why the first was withdrawn"
echo "  $DEMO_NAME down            stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/forced-change/docs/deep-dive.md. One service is left, and it can't be patched: the library is inside something bought from a supplier. The story of the whole week goes on to Friday. It starts again from Monday, and takes about seven minutes: $DEMO_NAME tour week"
