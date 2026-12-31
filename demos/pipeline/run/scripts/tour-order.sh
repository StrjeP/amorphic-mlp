#!/usr/bin/env bash
# tour-order.sh: the pipeline demo's fourth story, "An order in danger": the shops sell books, and a wholesaler delivers
# them. The system works the dates back, hears of trouble on Monday, and believes only what was counted. The reader
# chooses what to do about the trouble, and the story follows. Kept short on purpose: what happens, not why. The reasons
# are in docs/deep-dive.md. The other people outside (publishers, an accountant) are at work too: tour-accountant.sh
# tells of the accountant, and the guide of them all. Simulated mornings run to 2027-02-12, or 02-22 with a new date. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true
REST=""

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour order [--no-pause] [--rest elsewhere|new-date]

Tells the fourth story, "An order in danger", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). It needs uv. You approve an order by pressing Enter, and choose what to do when it
can't all come in time.
--no-pause runs straight through, approving every proposal.
--rest makes the choice beforehand (with --no-pause it is elsewhere unless you say new-date).
The full output of each step goes to .run/tour.log.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    --rest)
      case "${2:-}" in elsewhere|new-date) REST="$2" ;; *) usage >&2; exit 1 ;; esac
      shift 2 ;;
    -h|--help)  usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false
for each in jq python3 uv; do
  command -v "$each" >/dev/null || { echo "tour: needs $each on the PATH" >&2; exit 1; }
done

# What the shops expect of this book, and the state it is in.
shelves() { get /expectations | jq -c '[.asked[] | select(.what == "Enough of The Long Letter in every shop")][0]'; }

start_fresh

clear 2>/dev/null || true
bold "Pipeline demo: an order in danger"
echo
para "The same six shops now sell books, and you depend on somebody else to deliver them. Until now, every step ran in your own app. If one went wrong, you could look inside it, or run it again."
echo
para "A wholesaler is different. It takes a week to deliver, and all you see is what it tells you. The shops still expect the books to be there."
echo
dim "The wholesaler is made up, and played by a separate program. Days are simulated."
pause

bold "1. A popular book is running low"
printf '  Catching up with the shops, to the first week of February '
act_one
run nights 2027-02-01 2027-02-01
run books
run nights 2027-02-02 2027-02-05
echo "... done"
order="$(get /proposals | jq -c '[.[] | select(.id == "order-BK-017-1")][0] // {}')"
expect "$(jq -r '.kind' <<<"$order")" order "an order proposed for The Long Letter"
bold "  The system proposes: buy more of The Long Letter"
note "Evidence: $(jq -r '.evidence[0]' <<<"$order")"
note "The order: $(jq -r '.evidence[1]' <<<"$order"), in the shops by Friday"
note "It spends money, so it waits for you."
pause "Press Enter to approve"
approve_for order-BK-017-1 ""
approved

bold "2. The system works back from Friday"
note "$(shelves | jq -r '.parts[0].steps | map("\(.name) by \(.by | fromdate | strftime("%A"))") | "To be in the shops by Friday, the order should be " + join(" and ") + "."')"
note "If the wholesaler says nothing, you find out on Monday, and not on Friday."
pause

bold "3. On Monday, the order is in danger"
printf '  The weekend '
run nights 2027-02-06 2027-02-07
echo "... done"
now="$(shelves)"
expect "$(jq -r .state <<<"$now")" in_danger "the order on Monday"
note "On Monday morning, $(jq -r .danger <<<"$now")."
note "Nothing is late yet, and nothing has failed. But Friday can't be met, and you know it today."
pause

bold "4. You choose what to do"
more="$(get /proposals | jq -r '.[] | select(.id == "buy-elsewhere-BK-017-1") | .evidence[1] | capture(", (?<more>£[0-9.]+) more").more')"
note "1. Wait. The shops get the other 80 on Monday 22 February, at no extra cost."
note "2. Buy the other 80 elsewhere. It costs $more more, and Friday stands."
if [[ -z "$REST" ]]; then
  REST=elsewhere
  if [[ "$PAUSE" != true ]]; then
    dim "  (--no-pause chooses 2)"
  else
    printf '\n'
    while true; do
      read -r -p "Type 1 to wait, or 2 to buy elsewhere (Enter means 2): " answer
      case "$answer" in 1) REST=new-date; break ;; 2|"") break ;; esac
    done
  fi
fi
if [[ "$REST" == elsewhere ]]; then
  run approve buy-elsewhere-BK-017-1
  green "  You bought the other 80 elsewhere."
  choice="buy 80 elsewhere, for $more more"
  due="Friday 12 February"
else
  run approve new-date-BK-017-1
  green "  You gave the shops a new date for the other 80."
  choice="wait for the other 80"
  due="Monday 22 February"
fi
note "What was agreed before is kept on record, with what changed and who agreed to it."
pause

bold "5. The boxes are counted"
printf '  The rest of the week '
run nights 2027-02-08 2027-02-11
echo "... done"
first="$(shelves | jq -c '.parts[0]')"
counted="$(jq -r '.found | capture("^(?<n>[0-9]+) counted").n' <<<"$first")"
said="$(jq -r '.found | capture("said (?<n>[0-9]+)$").n // "the same"' <<<"$first")"
expect "$counted of $said" "159 of 160" "what was counted on Friday"
note "On Friday the wholesaler's box arrives. It said it sent $said, and it has charged for $said. There are $counted."
note "Both numbers are kept, and only the count is believed. One short is near enough, by a rule set beforehand."
if [[ "$REST" == new-date ]]; then
  printf '  On to Monday 22 February '
  run nights 2027-02-12 2027-02-21
  echo "... done"
  note "The other 80 arrive, and all 80 are there."
fi
now="$(shelves)"
expect "$(jq -r .state <<<"$now")" met "what the shops expected"
total="$(jq '[.parts[].found | capture("^(?<n>[0-9]+) counted").n | tonumber] | add' <<<"$now")"
pause

bold "What just happened"
echo "  The shops expected:      enough of one book, by Friday 12 February"
echo "  Trouble was heard:       on Monday, four days before"
echo "  You chose to:            $choice"
echo "  Counted in:              $total of 240, by $due"
echo "  Believed:                what was counted, not what was said"
echo
echo "  $DEMO_NAME progress BK-017-1   the wholesaler's order, day by day"
echo "  $DEMO_NAME down                stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/pipeline/docs/deep-dive.md. Next, one missing book makes somebody else's figures wrong: $DEMO_NAME tour accountant"
