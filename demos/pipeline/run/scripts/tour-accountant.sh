#!/usr/bin/env bash
# tour-accountant.sh: the pipeline demo's fifth story, "Sent out, and checked on return": an accountant works out each
# shop's VAT, and the figures are checked against the totals we sent. It follows on from tour-order.sh, whose one missing
# book is what makes them wrong, and runs that story quietly first. Nothing is proposed: the reader only watches. Kept
# short on purpose: what happens, not why. The reasons are in docs/deep-dive.md. Simulated mornings run to 2027-03-09.
# The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour accountant [--no-pause]

Tells the fifth story, "Sent out, and checked on return", in about two minutes, starting from a fresh run (it stops a
running demo and removes what it wrote first). It needs uv. See "$DEMO_NAME tour order" before it. Nothing needs your
approval: you only watch. --no-pause runs straight through.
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
for each in jq python3 uv; do
  command -v "$each" >/dev/null || { echo "tour: needs $each on the PATH" >&2; exit 1; }
done

# What came in the post one morning, one thing to a line.
post() { get /expectations | jq -r --arg day "$1" '.mornings[] | select(.day == $day) | .came[]'; }
# What is expected of the month's figures, and the state it is in.
vat() { get /expectations | jq -c '[.asked[] | select(.what == "February\u0027s VAT figures")][0]'; }

start_fresh

clear 2>/dev/null || true
bold "Pipeline demo: sent out, and checked on return"
echo
para "February is over, and each shop pays VAT, a tax on what it sells. You know what each shop sold and bought. Only the accountant knows what is taxed, and what comes off."
echo
para "So your totals go out, and tax figures come back. You couldn't have worked them out yourself, so how do you know they are right?"
echo
dim "New here? See the order first: $DEMO_NAME tour order"
dim "The accountant is made up, and played by a separate program. Days are simulated, and none of this is tax advice."
pause

bold "1. The totals go to the accountant"
printf '  Catching up with the shops, to the end of February '
act_one
run nights 2027-02-01 2027-02-01
run books
run nights 2027-02-02 2027-02-05
run approve order-BK-017-1
run nights 2027-02-06 2027-02-07
run approve buy-elsewhere-BK-017-1
run nights 2027-02-08 2027-02-28
echo "... done"
run mornings 2027-03-02
now="$(vat)"
expect "$(jq -r '"\(.state), due \(.on)"' <<<"$now")" "waiting, due 2027-03-31" "February's VAT, sent out"
note "Each shop's sales and purchases go out on Monday 1 March. The answer is due by the end of the month."
expected="$(post 2027-03-02 | sed -n 's/.*they expect to be done on //p')"
expect "$expected" "Friday 5 March" "when the accountant expects to be done"
note "On Tuesday the accountant says they have them, and expect to be done on $expected."
pause

bold "2. The figures come back, and one doesn't match"
run mornings 2027-03-05
back="$(post 2027-03-05 | sed -n 's/^February.s VAT, worked out: sent back, since for //p')"
used="$(sed -n 's/.*purchases are \(£[0-9.]*\) where.*/\1/p' <<<"$back")"
sent="$(sed -n 's/.*where we sent \(£[0-9.]*\)$/\1/p' <<<"$back")"
expect "${back%%,*}" leeds "the shop whose figures don't match"
note "They come on Friday, as the accountant said. The system compares the totals they used with the totals you sent."
note "For Leeds, you sent purchases of $sent. They used $used."
pause

bold "3. It's the missing book"
expect "$(get /expectations | jq -r '[.asked[].parts[] | select(.id | endswith("BK-017-1"))][0].found')" \
  "159 counted, where the wholesaler said 160" "what was counted in the last story"
apart="$(jq -nr --arg a "${used#£}" --arg b "${sent#£}" '(($a | tonumber) - ($b | tonumber)) * 100 | round / 100')"
expect "$apart" 4.79 "the price of one copy"
note "The two are £$apart apart, which is the price of one copy. The wholesaler charged for 160 books, and you counted 159. The missing one was for Leeds."
note "The accountant had worked from the wholesaler's bill."
pause

bold "4. The figures go straight back"
now="$(vat)"
expect "$(jq -r .state <<<"$now")" waiting "February's VAT, sent back"
note "They go back on the same day, with that one line. Nobody had to spot it, and nobody had to approve it."
note "The work has failed the check, but nothing is late. There are still more than three weeks."
pause

bold "5. They come back right"
run mornings 2027-03-09
now="$(vat)"
expect "$(jq -r '.state + ": " + .parts[0].found' <<<"$now")" "met: worked from the totals we sent" "February's VAT"
table="$("$DEMO" vat | tee -a "$LOG")"
shops="$(awk '/^  shop /{on=1; next} on && NF==0{exit} on{n++} END{print n}' <<<"$table")"
leeds="$(awk '$1 == "leeds" {print $3}' <<<"$table")"
expect "£$leeds" "$sent" "Leeds' purchases, as the accountant used them"
note "On Tuesday 9 March every total they used is one that you sent. For Leeds, that is £$leeds."
note "The figures are kept with both names: yours for the totals, and the accountant's for the tax. A person sends each shop's return."
pause

bold "What just happened"
echo "  Sent out:                sales and purchases, for $shops shops"
echo "  Came back wrong:         once, over one missing book"
echo "  Found by:                comparing what they used with what you sent"
echo "  Came back right:         on Tuesday 9 March, 22 days early"
echo "  Not checked:             the accountant's judgement, so their name is on it"
echo
echo "  $DEMO_NAME vat    every shop's figures, and who stands behind them"
echo "  $DEMO_NAME down   stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/pipeline/docs/deep-dive.md. Next, one shop's file is late, and several jobs are waiting for it: $DEMO_NAME tour network"
