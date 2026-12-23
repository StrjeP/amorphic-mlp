#!/usr/bin/env bash
# tour.sh: the forced change demo in nine panels, narrated in plain words from the reader's side. The reader is in charge
# of a shop's six small services when a notice arrives: a library has a hole, and everything containing it must be
# patched by Friday. An AI writes the change once, as a rewrite. From then on the rewrite is an asset: it can be read, run
# again with the same result, corrected once for every service, and audited afterwards. The detail goes to .run/tour.log.
set -euo pipefail

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8500}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
LOG="$RUN_DIR/tour.log"
PAUSE=true
LABELS=""

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour [--no-pause] [--labels older|off|accept]

Tells the story in nine panels, in about seven minutes, starting from a fresh run (it stops a running demo and removes
what it wrote first). You are in charge: you approve the rewrite and each patched service by pressing Enter, and you are asked two
questions: which of two answers is right, and what to do about a service that can't be patched.
--no-pause runs straight through, approving everything and saying that the original answer is right.
--labels answers the second question beforehand (--no-pause on its own accepts the risk for a week).
No AI is called, and nothing is spent. The full output of each step goes to .run/tour.log.
TEXT
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    --labels)
      case "${2:-}" in older|off|accept) LABELS="$2"; shift 2 ;; *) usage >&2; exit 1 ;; esac ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false
command -v jq >/dev/null || { echo "tour: needs jq on the PATH" >&2; exit 1; }

bold()  { printf '\n\033[1m%s\033[0m\n' "$*"; }
dim()   { printf '\033[2m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
red()   { printf '\033[31m%s\033[0m\n' "$*"; }
para()  { printf '%s\n' "$*" | fold -s -w 100 | sed 's/ *$//'; }
note()  { printf '%s\n' "$*" | fold -s -w 96 | sed -e 's/ *$//' -e '1s/^/  /' -e '2,$s/^/    /'; }

pause() {
  if [[ "$PAUSE" == true ]]; then
    printf '\n'
    read -r -p "${1:-Press Enter to go on} (Ctrl-C to stop) " _
  fi
}

# Runs a demo command with its output in the log. On failure, shows the end of the log and stops.
run() {
  printf '\n$ %s %s\n' "$DEMO_NAME" "$*" >> "$LOG"
  if ! "$DEMO" "$@" >> "$LOG" 2>&1; then
    red "  $DEMO_NAME $* failed. The end of $LOG:"
    tail -15 "$LOG" | sed 's/^/    /'
    exit 1
  fi
}

# Runs a demo command, and shows what it printed below its heading.
show() {
  local out
  printf '\n$ %s %s\n' "$DEMO_NAME" "$*" >> "$LOG"
  out="$("$DEMO" "$@" 2>&1)" || { red "  $DEMO_NAME $* failed:"; printf '%s\n' "$out" | tail -15; exit 1; }
  printf '%s\n' "$out" >> "$LOG"
  printf '%s\n' "$out" | sed -n '/^.\[1m/,$p' | sed -e 1d -e 's/^/  /' -e 's/ *$//'
}

get() { curl -fsS "$APP_URL$1"; }
trial() { get /trials | jq -r --arg s "$1" ".[] | select(.service == \$s) | $2"; }

SUMMARY=()
row() { SUMMARY+=("$(printf '  %-3s %-44s %s' "$1" "$2" "$3")"); }

# A day's requests, answered by whatever serves, with a line on how the customers and staff fared.
day() {
  local from
  run up
  from="$(wc -l < "$LOG")"
  run run "$1"
  note "$2 $(tail -n "+$((from + 1))" "$LOG" | sed -n 's/^  \([0-9]* of [0-9]* answered right\.\).*/\1/p' | tail -1)"
}

# The reader has a patched build take over.
take_over() {
  if [[ "$PAUSE" == true ]]; then pause "Press Enter to let the patched $1 take over"; else dim "  (approved: --no-pause approves everything)"; fi
  run take-over "$1"
  green "  The patched $1 now serves. Who approved it, and which build, are on record."
}

# The reader has read the rewrite, and says it may be used.
approve_rewrite() {
  if [[ "$PAUSE" == true ]]; then pause "You have read it and it is proved. Press Enter to approve it for use"; else dim "  (approved: --no-pause approves everything)"; fi
  run rewrite approve
  green "  Approved. Your name and the day are on record, for this version of the rewrite only."
}

# --- The start -----------------------------------------------------------------------------
"$DEMO" down >/dev/null 2>&1 || true
if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
  red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
  exit 1
fi
mkdir -p "$RUN_DIR"
: > "$LOG"
clear 2>/dev/null || true

bold "Patched by Friday: a narrated tour"
echo
para "You are in charge of a shop's six small services. They all work, and nobody wants to touch them. This morning a notice arrived about a library, a ready-made piece of software that others are built from. It has a security hole, and everything that contains it must be patched by Friday."
echo
para "In the fixed library, some of the names that other code calls it by have changed. So each service's own code must change too. You want:"
echo
note "1. Every service patched by Friday, or a person knowingly accepting the one that isn't."
note "2. Nobody given a wrong answer by the patch."
note "3. To be able to show afterwards exactly what was changed, and why."
echo
para "An AI could change each service in turn. You would then have several separate changes to read, and asking again might give you different ones. Here the AI writes the change once, as a short set of rules, called a rewrite. Ordinary software applies the rules, and the same rules on the same code give the same result every time."
echo
dim "The shop, the library and the notice are made up. The AI's work is real, and was recorded beforehand:"
dim "no AI is called, and nothing is spent. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · Monday: where is it?"
printf '  Starting the app, which builds the six services (the first time takes longer) '
run up
echo "... up"
found="$(get /notices/long-dates)"
para "$(jq -r '"The notice: \(.says | rtrimstr(".")). \(.fixed) has the fix."' <<<"$found")"
echo
para "A build is a service made ready to run. Every build here says what is inside it, so nobody has to remember or guess:"
echo
jq -r '(.contain[] | "    \(.service | . + " " * (12 - length)) used by \(.faces | . + " " * (10 - length)) " + (if (.way | length) == 1 then "contains it" else "contains it, inside \(.way[0].library) from \(.way[0].supplier)" end)),
  (.clear[] | "    \(. | . + " " * (12 - length)) " + " " * 18 + " doesn'\''t contain it")' <<<"$found"
echo
note "$(jq -r '"\(.contain | length) of \((.contain | length) + (.clear | length)) contain it. In labels it is hidden inside a library bought from a supplier."' <<<"$found")"
echo
para "Is the hole real? A copy of checkout is asked for a date 60 digits long, in a program of its own, so the one serving customers isn't touched:"
h="$(curl -fsS -X POST "$APP_URL/hole/long-dates/checkout")"
run hole checkout
note "$(jq -r '"\(if .tried[0].stuck then "No answer after \(.seconds) seconds, so it was stopped. Each digit more takes it about twice as long: it would be busy for hundreds of years." else "It answered: \(.tried[0].said)." end)"' <<<"$h")"
day 2027-03-01 "Monday's requests:"
row 1 "found inside the builds" "5 of 6 contain it"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · What's the plan?"
p="$(get /plan/long-dates)"
run plan
para "The goal: nothing running contains the old library. The part of the system called the planner works out the steps, and looks for the way that needs least work from the AI:"
echo
jq -r '.steps[] | "    \(.number). \(.does)" + (if .service != null then " (\(.faces))" else "" end)' <<<"$p"
echo
note "Nobody told it to write one rewrite and use it four times. The services that customers reach come first."
note "It has no plan for labels: the library is inside a supplier's, and that isn't your code to change. That one waits for Friday."
row 2 "a plan for the week" "one rewrite, used four times"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · Written once"
run rewrite write
para "The AI was given the library's release notes and one service, checkout. This is all it wrote:"
echo
show rewrite show
echo
note "The two rules at the end are the whole change, for every service: what was called parseIso is now readIso, and what was called parse is now read. It holds no program that you would have to trust, and a person can read it in a minute."
run rewrite prove
note "$(get /rewrites | jq -r '.[-1] | "Before it is used, it is proved: \(.changed) examples come out as they should, \(.left) are left alone as they should be, and running it a second time finds nothing more to do."')"
approve_rewrite
echo
para "Now it is applied to checkout, by ordinary software. This is the line it changed, before and after:"
run rewrite apply checkout
echo
show rewrite show checkout
echo
note "The rules do what they say. But does checkout still give the right answers? The patched one has yet to show it. So it is sent everything the old one is sent, and customers get only the old one's answers."
day 2027-03-02 "Tuesday's requests:"
note "$(trial checkout '.standing | "The patched checkout was asked the same \(.compared) things (\(.needed) are needed), and answered \(.differs | length | if . == 0 then "none" else tostring end) differently."')"
take_over checkout
h="$(curl -fsS -X POST "$APP_URL/hole/long-dates/checkout")"
run hole checkout
note "$(jq -r '"Asked for the same very long date, the old one is " + (if .tried[0].stuck then "still stuck" else "not stuck" end) + ". The patched one " + (if .tried[1].stuck then "is stuck too." else "says at once: \(.tried[1].said | sub("^refused: "; ""))." end)' <<<"$h")"
row 3 "a short rewrite, proved and approved" "checkout patched on Tuesday"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Used again"
run rewrite apply delivery
para "delivery was written by somebody else, who calls the library in another way. The same rewrite finds that too:"
echo
show rewrite show delivery
run rewrite apply gift-cards
echo
day 2027-03-03 "Wednesday's requests:"
before="$(trial delivery '.standing.compared')"
run replay delivery
note "delivery gets 40 requests a day, so it has $before, and 100 are needed. The deadline doesn't lower that. Instead, what it was asked earlier in the week is sent again to both builds, which makes $(trial delivery '.standing.compared'). None differ."
take_over delivery
row 4 "the same rewrite, code written differently" "delivery patched on Wednesday"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · The quiet one"
para "gift-cards is asked about six things a day. Waiting for 100 would take nearly three weeks. So its earlier requests are sent again too."
run replay gift-cards
note "$(trial gift-cards '.standing | "\(.compared) compared, \(.differs | length | if . == 0 then "none" else tostring end) different. It has earned its place."')"
take_over gift-cards
run rewrite apply returns
note "Keep gift-cards in mind. The fourth and last service, returns, is patched too, and starts being compared."
row 5 "a quiet service, on earlier requests" "gift-cards patched on Wednesday"
pause

# --- Panel 6 -------------------------------------------------------------------------------
bold "6 · Thursday: caught"
para "returns decides at the till whether something may be brought back, within 28 days. Its patched build passed every test it was given. Then Thursday's customers came:"
echo
day 2027-03-04 "Thursday's requests:"
t="$(get /trials | jq -c '.[] | select(.service == "returns")')"
note "$(jq -r '.standing | "But the patched returns, answering alongside, disagreed on \(.differs | length) of \(.compared). So the governor, the part of the system that weighs the evidence, holds it back, with one day left."' <<<"$t")"
echo
l="$(get /today/long-dates | jq -c '.lines[] | select(.service == "returns")')"
note "Waiting costs: $(jq -r '.waiting' <<<"$l")."
note "Letting it go costs: $(jq -r '.letting' <<<"$l")."
echo
para "The first one it disagreed on:"
echo
jq -r '.standing.differs[0] | "    The receipt says     \(.request[0])", "    Today is             4 March 2027", "    The old build says   \(.wanted)", "    The patched build    \(.got)"' <<<"$t"
word=""
if [[ "$PAUSE" == true ]]; then
  while [[ -z "$word" ]]; do
    printf '\n'
    read -r -p "Which is right? (old or patched) " word
    case "$word" in old|patched) ;; *) echo "Type old or patched."; word="" ;; esac
  done
else
  word=old
  dim "  (which is right? answered old)"
fi
note "The old library reads people's dates with the day first: 2 March, two days ago. The fixed library tries the month first: 3 February, 29 days ago. Its release notes don't say so. (The library was made that way on purpose, for this story.)"
if [[ "$word" == patched ]]; then
  note "So the customer would be refused a refund two days after buying. To let the story go on, the tour says old. It is recorded as the tour's word, not yours."
  DEMO_APPROVER="the tour" run rewrite withdraw returns
else
  run rewrite withdraw returns
  green "  Noted. The customer had the right answer all along, because the old build was still the one serving."
fi
note "The rewrite is withdrawn, for that reason, and what was caught becomes a test that every later build must pass."
echo
para "The AI was told what its rewrite had missed. This is its next version:"
run rewrite write
echo
show rewrite show
run rewrite prove
echo
note "One rule has changed: a person's date is now read with the day first. Your first approval doesn't cover it."
approve_rewrite
row 6 "a wrong answer, caught before it was used" "rewrite 1.0 withdrawn, 1.1 approved"
pause

# --- Panel 7 -------------------------------------------------------------------------------
bold "7 · One catch, every service"
para "The fault was in the rules, so every service they patched is in doubt. The new version is run over all four again, from their original code, and the builds are compared:"
echo
run rewrite again
printf '    %-12s %s\n' checkout "the same build as before, so there is nothing to do"
printf '    %-12s %s\n' delivery "the same build as before, so there is nothing to do"
printf '    %-12s %s\n' returns "a different build, in place of the one held"
red "    gift-cards   A DIFFERENT BUILD, and the faulty one is in use"
echo
para "gift-cards had the same fault, and has been serving since Wednesday. It had passed on everything it was asked, because every card it was asked about ran out at the end of a month, and there is no month 28, 30 or 31 to mistake it for. No customer had met it yet. They would have."
run replay gift-cards
run case gift-cards 01/04/2027 2027-03-04
note "So a case is added that would have shown it: a card good until 01/04/2027, shown on 4 March. The build serving says expired. The new one says accepted."
take_over gift-cards
run replay returns
note "$(trial returns '.standing | "returns, sent the whole week again: \(.compared) compared, \(.differs | length | if . == 0 then "none" else tostring end) different."')"
take_over returns
row 7 "one correction, applied to all four" "a fault nobody had met, found and fixed"
pause

# --- Panel 8 -------------------------------------------------------------------------------
bold "8 · Friday: the one you can't patch"
day 2027-03-05 "Friday's requests:"
para "Only labels still has the hole. Its supplier has no fix yet, and today is the last day. There are three ways out:"
w="$(get /ways/labels)"
run ways labels
echo
jq -r '.ways[] | "    \(.name | . + " " * (8 - length)) \(.does)", "             the hole is \(if .closes then "closed" else "STILL OPEN" end); \(if .name == "accept" then "nothing to do by hand" else (.costs | split(",")[0]) end)"' <<<"$w"
echo
note "The older version had to earn its place like any other build. By Monday evening it hadn't. Now it has: $(jq -r '.ways[] | select(.name == "older") | .shown' <<<"$w")."
way="$LABELS"
if [[ -z "$way" && "$PAUSE" == true ]]; then
  while [[ -z "$way" ]]; do
    printf '\n'
    read -r -p "Which do you choose? (older, off or accept) " way
    case "$way" in older|off|accept) ;; *) echo "Type older, off or accept."; way="" ;; esac
  done
else
  way="${way:-accept}"
  dim "  (answered $way)"
fi
case "$way" in
  older)
    run choose labels older
    green "  The older version now serves. Labels for things that keep more than a week are written by hand."
    row 8 "labels, back to its older version" "nothing running contains the library" ;;
  off)
    run choose labels off
    green "  labels is off. Every label is written by hand until the supplier has a fix."
    row 8 "labels, turned off" "nothing running contains the library" ;;
  accept)
    run choose labels accept 2027-03-12
    green "  Recorded: you accept the risk, for this build only, until Friday 12 March."
    note "It ends by itself. A week goes by, and then another weekend:"
    run run 2027-03-08
    run run 2027-03-15
    note "Monday 15 March. The governor: labels $(get /today/long-dates | jq -r '.lines[] | select(.service == "labels") | .says')."
    again=""
    if [[ "$PAUSE" == true ]]; then
      while [[ -z "$again" ]]; do
        printf '\n'
        read -r -p "Which do you choose now? (older, off or accept) " again
        case "$again" in older|off|accept) ;; *) echo "Type older, off or accept."; again="" ;; esac
      done
    else
      again=older
      dim "  (answered older)"
    fi
    case "$again" in
      older) run choose labels older; green "  The older version now serves." ;;
      off) run choose labels off; green "  labels is off." ;;
      accept) run choose labels accept 2027-03-22; green "  Recorded, until Monday 22 March. Then you are asked again." ;;
    esac
    if [[ "$again" == accept ]]; then row 8 "a risk accepted for a week, twice" "asked again each time it ends"
    else row 8 "a risk accepted for a week, then closed" "asked again when it ended"; fi ;;
esac
pause

# --- Panel 9 -------------------------------------------------------------------------------
bold "9 · Can you show what was done?"
para "Suppose somebody asks next year. Ask an AI to make a change again, and you may get a different one, so it can't be checked that way. A rewrite can. Every use of a rewrite is done again now, on the original code, and the build it gives is compared with the one written down at the time:"
echo
a="$(curl -fsS -X POST "$APP_URL/audit")"
run audit
jq -r '.uses[] | "    \(.service | . + " " * (12 - length)) rewrite \(.rewrite | split("@")[1])   then \(.logged[:8])   now \(.again[:8])   " + (if .same then "the same" else "NOT THE SAME" end)' <<<"$a"
echo
note "$(jq -r '"\([.uses[] | select(.same)] | length) of \(.uses | length) are exactly the same, to the last byte. " + (if .unexplained == [] then "And nothing is serving that isn'\''t your own code, or your own code changed by a rewrite you can read." else "NOT EXPLAINED: \(.unexplained | join(", "))." end)' <<<"$a")"
h="$(curl -fsS -X POST "$APP_URL/hole/long-dates")"
run hole
note "$(jq -r '([.tried[] | select(.stuck) | .service]) as $stuck | "The hole itself is tried once more, on whatever serves now: " + (if $stuck == [] then "all \(.tried | length) refuse the very long date at once." else "\($stuck | join(", ")) still gets stuck. The others refuse at once." end)' <<<"$h")"
s="$(get /took/long-dates)"
echo
note "$(jq -r '[.uses[] | {rewrite: (.rewrite | split("@")[1]), by: .allowed.by}] | unique | map("version \(.rewrite) by \(.by)") | "The record also says who approved the rewrite before it was used: " + join(", ") + "."' <<<"$a")"
echo
para "And what it took. (Tokens are how an AI's work is measured and charged for.)"
echo
show took
echo
note "So this didn't save the AI's work. What it gives you is one change that can be read, corrected once for every service, and checked by anyone."
row 9 "every change made again, and compared" "$(jq -r '"\([.uses[] | select(.same)] | length) of \(.uses | length) the same"' <<<"$a")"

# --- The end -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-44s %s\n' "" "What was done" "How it ended"
for r in "${SUMMARY[@]}"; do echo "$r"; done
echo
open="$(jq -r '.open' <<<"$s")"
note "1. Patched by Friday: the four you could patch. $(if [[ "$open" == 0 ]]; then echo "Nothing running contains the old library now."; else echo "labels still has it, and you have accepted that, until a date."; fi)"
note "2. Wrong answers given: none. One fault was held before it was used, and one was replaced before anybody met it."
note "3. What was changed, and why: on record, and it can be made again."
echo
para "To make every change again and compare: $DEMO_NAME audit. To do each step by hand, follow demos/forced-change/docs/guide.md. When you're done: $DEMO_NAME down"
echo
para "This is the last of the five demos. docs/README.md says what else there is to read."
