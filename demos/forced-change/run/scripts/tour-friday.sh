#!/usr/bin/env bash
# tour-friday.sh: the forced change demo's third story, "The one you can't patch": the library is inside something bought
# from a supplier, who has no fix, so the reader chooses between an older version, turning the service off, and accepting
# the risk until a date. The first two stories run quietly first, to Thursday 4 March 2027. The choice is real, and the
# words follow it. Kept short on purpose: the reasons are in docs/deep-dive.md. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true
LABELS=""

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour friday [--no-pause] [--labels older|off|accept]

Tells the third story, "The one you can't patch", in about two minutes, starting from a fresh run (it stops a running
demo and removes what it wrote first). See "$DEMO_NAME tour caught" before it. You are asked what to do about a service
that can't be patched, and what follows depends on your answer.
--no-pause runs straight through: it accepts the risk for a week, and then goes back to the older version.
--labels answers the first question beforehand.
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

# Asks which way out to take, and leaves the answer in WAY. $1 is the question, $2 the answer when nobody is there to ask.
ask_way() {
  WAY=""
  if [[ "$PAUSE" != true ]]; then
    WAY="$2"
    echo
    dim "  ($1 answered $WAY)"
    return
  fi
  while [[ -z "$WAY" ]]; do
    printf '\n'
    read -r -p "$1 (older, off or accept) " WAY
    case "$WAY" in older|off|accept) ;; *) echo "Type older, off or accept."; WAY="" ;; esac
  done
}

# How many labels were written by hand on the last day that was run.
by_hand() { sed -n 's/.* answered right\. \([0-9]*\) done by hand\..*/\1/p' "$LOG" | tail -1; }

# How many services in use contain the library.
still_open() { get /took/long-dates | jq -r '.open'; }

start_fresh
clear 2>/dev/null || true
bold "Forced change demo: the one you can't patch"
echo
para "A library has a security hole, and everything that contains it must be patched by Friday. It is Friday, and four of the five services are patched."
echo
para "The last is labels, which prints labels in the warehouse. The library is hidden inside something bought from a supplier, so its code isn't yours to change. The supplier has no fix yet."
echo
dim "New here? The first story is $DEMO_NAME tour"
dim "The shop, the library and the supplier are invented. No AI is called."
pause

bold "1. There are three ways out"
printf '  Catching up with Monday to Thursday '
monday_to_wednesday
thursday
echo "... done"
run run 2027-03-05
expect "$(still_open)" 1 "how many services in use contain the library"
note "The system can't patch labels, so it lays out what you can do:"
echo
echo "    older    go back to an older version, from before the supplier's part was added"
echo "    off      turn it off until the supplier has a fix"
echo "    accept   leave it running, and accept the risk until a date"
pause

bold "2. Each has a price"
w="$(get /ways/labels)"
run ways labels
expect "$(jq -r '[.ways[] | "\(.name) \(.closes)"] | join(", ")' <<<"$w")" "older true, off true, accept false" "which ways out close the hole"
older="$(jq -r '.ways[] | select(.name == "older") | .costs | capture("^(?<n>[0-9]+) of today.s 80 ").n' <<<"$w")"
expect "$older" 9 "how many of today's labels the older version can't print"
echo "              The hole       Labels written by hand today"
echo "    older     closed         $older of 80"
echo "    off       closed         all 80"
echo "    accept    still open     none"
echo
note "The older version can't print labels for things that keep for more than a week. These are today's figures, and another day's will differ."

bold "3. You choose"
note "The system can count labels. It can't say how much an open hole matters to you."
if [[ -n "$LABELS" ]]; then WAY="$LABELS"; dim "  (answered $WAY)"; else ask_way "Which do you choose?" accept; fi
first="$WAY"
echo
case "$first" in
  older) run choose labels older; green "  The older version is now the one in use. That was your choice, and it is on record." ;;
  off) run choose labels off; green "  labels is off. That was your choice, and it is on record." ;;
  accept) run choose labels accept 2027-03-12
    green "  You accept the risk until Friday 12 March. Your name is on record, for this version only." ;;
esac
pause

bold "4. A week goes by"
run run 2027-03-08
last="$first"
if [[ "$first" == accept ]]; then
  expect "$(get /today/long-dates | jq -r '.lines[] | select(.service == "labels") | .says | test("is accepted until")')" true "whether the risk is still accepted on 8 March"
  note "Monday 8 March: you aren't asked anything. The risk is still accepted."
  run run 2027-03-15
  expect "$(get /today/long-dates | jq -r '.lines[] | select(.service == "labels") | .says | test("must choose again")')" true "whether the system asks again on 15 March"
  note "Monday 15 March: the date has passed. The system says that labels still has the hole, and that somebody must choose again."
else
  hand="$(by_hand)"
  if [[ "$first" == older ]]; then
    note "On Monday 8 March, $hand of the 80 labels are written by hand. On Friday it would have been $older. The price changes from day to day."
  else
    expect "$hand" 80 "how many labels were written by hand on 8 March"
    note "On Monday 8 March, all 80 labels are written by hand, and so it goes on until the supplier has a fix."
  fi
  note "Had you accepted the risk, you would have been asked again as soon as its date had passed."
fi

if [[ "$first" == accept ]]; then
  pause
  bold "5. You choose again"
  ask_way "Which do you choose now?" older
  last="$WAY"
  echo
  case "$last" in
    older) run choose labels older; green "  The older version is now the one in use." ;;
    off) run choose labels off; green "  labels is off, until the supplier has a fix." ;;
    accept) run choose labels accept 2027-03-22; green "  You accept the risk until Monday 22 March. Then you will be asked again." ;;
  esac
fi
if [[ "$last" == accept ]]; then
  expect "$(still_open)" 1 "how many services in use contain the library"
  hole="open in labels, and accepted by you until 22 March"
else
  expect "$(still_open)" 0 "how many services in use contain the library"
  note "Nothing in use contains the library any more."
  hole="closed everywhere"
fi
pause

bold "What just happened"
echo "  Patched by Friday:      4 of 5"
case "$first" in
  older) echo "  The fifth:              went back to its older version" ;;
  off) echo "  The fifth:              turned off" ;;
  accept) echo "  The fifth:              left running for a week, with the risk accepted by you"
    echo "  When the date passed:   you were asked again" ;;
esac
echo "  The hole now:           $hole"
echo
echo "  $DEMO_NAME took     when each service was patched, and who approved it"
echo "  $DEMO_NAME down     stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/forced-change/docs/deep-dive.md. One question is left. Could you show somebody, a year from now, exactly what was changed? The story of the whole week ends with that. It starts again from Monday, and takes about seven minutes: $DEMO_NAME tour week"
