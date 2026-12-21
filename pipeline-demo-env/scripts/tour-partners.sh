#!/usr/bin/env bash
# tour-partners.sh: the data pipeline demo's second act in eight panels, narrated in plain words from the reader's side.
# The shops sell books, and most of what is expected now rests on people outside: suppliers, a wholesaler, an accountant.
# The reader is told what is expected, hears of trouble while there is time, believes only what was checked, and meets a
# new request from data already kept. Act 1 runs quietly first, to 14 January 2027; this act is 1 February to 9 March.
# The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true
REST=""

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour partners [--no-pause] [--rest elsewhere|new-date]

Tells act 2, "Work you don't run", in eight panels, in about eight minutes, starting from a fresh run (it stops a running
demo and removes what it wrote first). What is expected of you now rests on other people. You approve what is proposed
by pressing Enter, and choose what to do when an order can't all come in time; the story follows your answer.
--no-pause runs straight through, approving every proposal.
--rest answers the question beforehand (with --no-pause it is elsewhere unless you say new-date).
The full output of each step goes to .run/tour.log.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    --rest)
      case "${2:-}" in elsewhere|new-date) REST="$2" ;; *) usage >&2; exit 1 ;; esac
      shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false
for each in jq python3 uv; do
  command -v "$each" >/dev/null || { echo "tour: needs $each on the PATH" >&2; exit 1; }
done

# Every night from one to another, and what the mornings after them brought.
days() {
  local before
  before="$(get /expectations | jq '.mornings | length')"
  nights "$1" "$2"
  post "$before"
}

# The mornings since a count, for those that brought something or noticed something missing.
post() {
  get /expectations | jq -r --argjson n "$1" '
    def day: strptime("%Y-%m-%d") | mktime | strftime("%A %d %B") | sub(" 0"; " ");
    .mornings[$n:][] | (.day | day) as $d
    | (.came | select(length > 0) | "\($d), in the post: \(join("; "))."), (.noticed[] | "\($d), noticed: \(.).")' \
    | while IFS= read -r l; do note "$l"; done
}

# The page of expectations, without what is said of the lists.
page() {
  "$DEMO" expectations | tee -a "$LOG" | sed -n '/^Resting on other people:/,/^Until a new list/p' \
    | sed -e '/^Until a new list/d' -e 's/^/  /' -e 's/ *$//' | sed -e '${/^$/d;}'
}

# Asks the present a question and shows the answer.
ask() {
  local out
  out="$("$DEMO" "$@")" || { red "  $DEMO_NAME $* failed"; exit 1; }
  printf '\n$ %s %s\n%s\n' "$DEMO_NAME" "$*" "$out" >> "$LOG"
  dim "  \$ $DEMO_NAME $*"
  sed -e '1{/^$/d;}' -e 's/^\(.\)/  \1/' <<<"$out"
}

# How far the work of one expectation has got: its lines of the progress page, under the names of the states.
far() {
  "$DEMO" progress | tee -a "$LOG" | awk -v p="$1" '/^ +new +started/ {print "  " $0; next}
    index($0, p) == 1 {on=1; print "  " $0; next} on && /^  / {print "  " $0; next} {on=0}'
}

# What is proposed now, by the start of its name, which must be there: the story expects it.
proposed() {
  local p
  p="$(get /proposals | jq -c --arg id "$1" '[.[] | select(.id | startswith($id))][0] // empty')"
  if [[ -z "$p" ]]; then
    red "  The governor didn't propose $1. See $LOG" >&2
    get /proposals >> "$LOG"
    exit 1
  fi
  printf '%s' "$p"
}

# Shows a proposal in words, and approves it when the reader says so.
approve() {
  local p id
  p="$(proposed "$1")"
  id="$(jq -r .id <<<"$p")"
  bold "  The governor proposes: $2"
  jq -r '.why, (.evidence[] | "Evidence: \(.).")' <<<"$p" | while IFS= read -r l; do note "$l"; done
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve"
  else
    dim "  (approved: --no-pause approves every proposal)"
  fi
  run approve "$id"
  green "  Approved, and recorded with the evidence above."
}

# Act 1, without a word: December's shorter pipeline, and January's refund fix.
act_one() {
  run month
  run nights 2027-01-04 2027-01-10
  run fix
  run nights 2027-01-11 2027-01-13
  run approve sign-off-1.3-2027-01-12
  run approve publish-1.3
  run nights 2027-01-14 2027-01-14
  run replay 2027-01-04 2027-01-10
  run approve "$(proposed correct- | jq -r .id)"
}

start_fresh

clear 2>/dev/null || true
bold "The data pipeline demo, act 2: work you don't run"
echo
para "You run a nightly pipeline for six shops. In act 1 every step of it was yours: it ran in your app, that night, and told you what it did. Now the shops sell books, and what they expect of you rests on other people. Publishers send you lists when it suits them. A wholesaler takes a week to deliver. An accountant takes your figures away and brings back numbers you couldn't have made."
echo
para "You can't see inside any of them, and you can't run them again. You are still expected to deliver. So you want to know what is expected and who has it, to hear of trouble while there is time to act, and to believe what you are told only as far as it has been checked."
echo
dim "Days are simulated: each night runs at 02:00, and the post is opened at 06:00. The people outside are played by a"
dim "program of their own, which sees only what is posted to it. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · What is expected, and of whom?"
printf '  Starting the app, and running act 1 quietly '
run up
act_one
echo "... done"
nights 2027-02-01 2027-02-01
run books
note "From February the shops' files say which book was sold. A new step adds up each night's sales by book, so we know what is left on every shelf."
para "What we want to be true is an outcome, such as \"the book list is current\". What done properly means, and by when, is its expectation. This page has every one that rests on somebody else:"
echo
page
echo
note "Two suppliers owe us a list every Monday. Nothing of ours can make those lists. All we can do is say what we expect, and notice."
row 1 "both suppliers' first lists" "in, and every row read"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · An order that outlives the night"
days 2027-02-02 2027-02-05
para "A popular book is running low. More have to be bought, which spends money, so it waits for you."
approve order-BK-017- "buy more of The Long Letter, and have it in the shops by Friday"
echo
para "The shops expect only the Friday. The other dates are worked back from it, so that silence is noticed on Monday and not on Friday:"
get /expectations | jq -r '.asked[] | select(.what | startswith("Enough of The Long Letter")) | .parts[0].steps | map("\(.name) by \(.by | sub("Z$"; "Z") | fromdate | strftime("%A"))") + ["counted in by Friday"] | "    " + join(" -> ")'
echo
printf '  Each night is over in seconds. This will take a week, so the app is killed now, and started again '
kill -9 "$(cat "$RUN_DIR/app.pid")" 2>/dev/null || true
sleep 1
run up
echo "... up"
sent="$(ls "$RUN_DIR/records/post/the-wholesaler/to" | grep -c -- '-order-' || true)"
note "The order is still followed, and the wholesaler has been asked $([[ "$sent" == 1 ]] && echo once || echo "$sent times"): it was written down before it was sent, under a number of its own."
row 2 "240 copies ordered, expected by Friday" "nobody has said anything yet"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · 160 of 240"
days 2027-02-06 2027-02-07
note "It is Monday. Nothing is late, and nothing has failed. Two things are followed, and they have come apart: the work is going on, and the expectation is in danger:"
echo
far "Enough of The Long Letter"
echo
note "Friday can't be met as things are, and you know it today, with two ways out:"
jq -r '"1. A new date. " + (.why | sub("^.*?\\. This"; "This"))' <<<"$(proposed new-date-)" | while IFS= read -r l; do note "$l"; done
elsewhere="$(proposed buy-elsewhere-)"
jq -r '"2. Buy elsewhere. " + (.why | sub("^.*?\\. This"; "This")) + " (" + .evidence[1] + ")"' <<<"$elsewhere" | while IFS= read -r l; do note "$l"; done
if [[ -z "$REST" ]]; then
  REST=elsewhere
  if [[ "$PAUSE" == true ]]; then
    printf '\n'
    while true; do
      read -r -p "Type 1 for a new date, or 2 to buy elsewhere (Enter means 2): " answer
      case "$answer" in 1) REST=new-date; break ;; 2|"") break ;; esac
    done
  fi
fi
if [[ "$REST" == elsewhere ]]; then
  run approve "$(jq -r .id <<<"$elsewhere")"
  green "  You bought the other 80 elsewhere, and Friday stands."
  row 3 "Friday met, by buying 80 elsewhere" "in danger on Monday, settled on Monday"
else
  run approve "$(proposed new-date- | jq -r .id)"
  green "  You gave the shops a new date for the other 80."
  row 3 "80 copies moved to Monday 22 February" "in danger on Monday, settled on Monday"
fi
note "One expectation is now two orders. The record keeps what it was, why it changed and who agreed, and shows that both came from it:"
echo
"$DEMO" expectations | tee -a "$LOG" | awk '/^  Enough of The Long Letter/ {on=1; print "  " $0; next} on && /^    / {print "  " $0; next} {on=0}'
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · What didn't come, and what came short"
days 2027-02-08 2027-02-08
note "One supplier sent no list on Monday. No step failed, because no step of ours makes it. What noticed was the expectation: it knows who, and since when, and it has chased them. Until the list comes we use last week's, and say so:"
"$DEMO" shelves | tee -a "$LOG" | grep '^Titles:' | while IFS= read -r l; do note "$l"; done
days 2027-02-09 2027-02-11
note "Look at the last line. The wholesaler said they had sent 160 copies, and invoiced us for 160. We counted 159. Being told is not the same as knowing, so both are recorded, and only the count can meet the expectation. One short is near enough, by a rule we set."
echo
para "Here is that order from the day it was asked for. Complete is their word. Success is our own check:"
echo
ask progress BK-017-1
row 4 "a missing list, and a box one short" "noticed by us; nobody told us"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · Withdrawn while on order"
days 2027-02-12 2027-02-18
approve order-BK-040- "buy more of A Second Orchard"
days 2027-02-19 2027-02-21
echo
para "Look at what came with Monday's lists: Quillmark has withdrawn A Second Orchard, the book we ordered on Friday. It is on shelves, on order, and in the month's figures, and nobody has the whole picture. So ask what it touches:"
echo
ask touches BK-040
approve cancel-BK-040- "cancel the order, while the wholesaler still can"
note "The expectation is called off, with why and by whom. It is neither met nor missed, and nobody is chased for it. The rest needs nothing: the shops sell what they have."
row 5 "an order for a withdrawn book, cancelled" "found by asking what it touches"
pause

# --- Panel 6 -------------------------------------------------------------------------------
bold "6 · Out to the accountant, and back"
days 2027-02-22 2027-02-28
para "February is over, and each shop's VAT is due. We have the sales and the purchases. The accountant knows what carries VAT and what each shop paid elsewhere. So our totals go out, and we wait:"
before="$(get /expectations | jq '.mornings | length')"
run mornings 2027-03-09
post "$before"
echo
para "On Friday it came back worked from the wholesaler's invoice, which charged for 160 copies. We had counted 159 and sent the cost of those: the missing one was for Leeds. We can't check the accountant's judgement. We can check what it was worked from, so it went straight back with that one line. The work had failed, and the expectation was still on track, because there was time to do it again:"
echo
ask progress VAT, worked out
echo
note "What came back right:"
echo
"$DEMO" vat | tee -a "$LOG" | sed -n '/^  shop /,/^$/p' | sed '/^$/d'
echo
note "Two names stand behind it: ours for the sales and purchases, the accountant's for the VAT. A person sends each return. Nothing here files or pays anything, and none of it is tax advice."
row 6 "February's VAT, for six shops" "sent back once; two names behind it"
pause

# --- Panel 7 -------------------------------------------------------------------------------
bold "7 · A new request, and no new pipeline"
para "A site that ranks books asks how many copies of each were sold in the month. The usual answer is another pipeline: read a month of files again, clean them, add them up. Here the planner is told what is kept already."
p="$(get /popularity)"
jq -r '"What may leave: \(.mayLeave | join(", ")), and nothing else. Never a shop, and never a customer."' <<<"$p" | while IFS= read -r l; do note "$l"; done
if [[ "$PAUSE" == true ]]; then
  pause "It is data leaving the building, so it waits for you. Press Enter to agree"
else
  dim "  (agreed: --no-pause approves every proposal)"
fi
run popularity agree
p="$(get /popularity)"; echo "$p" >> "$LOG"
jq -r '"The planner made it in \(.way.steps | if length == 1 then "one step" else "\(length) steps" end), and read the shops'"'"' files \(if .way.passes == 0 then "no times at all" else "\(.way.passes) times" end). Made from the files, each night would take \(.way.nightFromFiles) reads.",
  "\(.copies) copies of \(.books) books were sent. The most popular was \(.top[0].title), \(.top[0].copies) copies.",
  "Not counted: \(.leftOut | map((.[:1] | ascii_upcase) + .[1:]) | join(", ")), which hasn'"'"'t agreed to it."' <<<"$p" \
  | while IFS= read -r l; do note "$l"; done
row 7 "the month's popular books, sent out" "one step, over data kept already"
pause

# --- Panel 8 -------------------------------------------------------------------------------
bold "8 · Every expectation at once"
para "The Long Letter kept selling, and has run low again. One more order, and then the page from panel 1, five weeks on."
approve order-BK-017- "buy more of The Long Letter"
echo
page
echo
para "Every expectation that waited on goods or figures and was met says what met it: something we counted, checked or did ourselves. Under the open ones is what we still wait to be told. One question is left. If the wholesaler went away now, which expectations couldn't be met?"
echo
ask without the wholesaler
row 8 "every expectation, on one page" "and who each one rests on"

# --- Summary -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-44s %s\n' "" "What was expected" "What we knew, and how"
printf '%s\n' "${SUMMARY[@]}"
echo
para "Nobody outside changed how they work, and you never saw inside any of them. You said what you expected, by when, and what to do otherwise, and each expectation was followed for as long as it took. Trouble showed on the day it could first be known. What you were told was kept apart from what was checked, and only what was checked met an expectation."
echo
para "Every decision is on record, with who made it and why: $DEMO_NAME decisions. To do each step by hand, follow docs/partners-guide.md. When you're done: $DEMO_NAME down"
