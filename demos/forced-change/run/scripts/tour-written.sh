#!/usr/bin/env bash
# tour-written.sh: the forced change demo's first story, "Written once": an AI writes a change once, as two rules that a
# person reads and approves, and ordinary software applies them to two services, Monday to Wednesday. Kept short on
# purpose: what happens, not why. The reasons are in docs/deep-dive.md. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour [--no-pause]

Tells the first story, "Written once", in about two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). You approve the rules, and then each patched service, by pressing Enter.
--no-pause runs straight through, approving everything.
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

# The words below say what happened, so stop if something else did.
expect() {
  [[ "$1" == "$2" ]] || { red "  Expected $3 to be $2, and it was $1. The detail is in $LOG"; exit 1; }
}

# The reader approves something: what Enter does, the command, and what to say once it is done.
approve() {
  if [[ "$PAUSE" == true ]]; then pause "Press Enter to $1"; else dim "  (approved: --no-pause approves everything)"; fi
  run $2
  green "  $3"
}

start_fresh
clear 2>/dev/null || true
bold "Forced change demo: written once"
echo
para "You are in charge of a shop's six small services. They all work, and nobody wants to touch them. On Monday a notice arrives: a piece of software that others are built from, called a library, has a security hole. Everything that contains it must be patched by Friday."
echo
para "The fixed library has new names for some of the things it does, so each service's own code must change too. An AI could change them one at a time. You would then have several changes to read, and if you asked again you might get different ones."
echo
dim "The shop, the library and the notice are invented. The AI's work is real, and was recorded beforehand:"
dim "no AI is called, and nothing is spent."
pause

bold "1. Every service says what is inside it"
printf '  Starting the six services (the first time takes longer) '
run up
echo "... up"
found="$(get /notices/long-dates)"
expect "$(jq -r '"\(.contain | length) \(.clear | length)"' <<<"$found")" "5 1" "how many contain the library, and how many don't"
jq -r '(.contain[] | "    \(.service | . + " " * (12 - length)) " + (if (.way | length) == 1 then "contains the library" else "contains it, inside something bought from \(.way[0].supplier)" end)),
  (.clear[] | "    \(. | . + " " * (12 - length)) doesn'\''t contain it")' <<<"$found"
note "Five of the six. Nobody had to remember, or guess."
run run 2027-03-01
pause

bold "2. The AI writes two rules"
note "It was given the library's release notes, and the code of one service, checkout. These are its rules:"
run rewrite write
echo
show rewrite show | sed -n '/recipeList:/,$p' | sed 1d
echo
note "What was called parseIso is now readIso, and what was called parse is now read. That is the whole change, for every service."
run rewrite prove
note "They have been tried on examples. Nothing can use them until you approve them."
approve "approve the rules" "rewrite approve" "Approved. Your name and the day are on record."
pause

bold "3. Ordinary software applies them to checkout"
run rewrite apply checkout
echo
show rewrite show checkout
echo
note "The change looks right. But does checkout still give the right answers? The patched one is sent every request that the old one gets, and customers see only the old one's answers."
run run 2027-03-02
expect "$(trial checkout '.standing | "\(.compared) \(.differs | length)"')" "120 0" "the requests compared, and the differences"
note "Tuesday: 120 requests, and none answered differently."
approve "let the patched checkout take over" "take-over checkout" "The patched checkout is now the one in use."
pause

bold "4. The same rules patch delivery"
run rewrite apply delivery
note "Somebody else wrote this one, in another way. The rules still find what to change:"
echo
show rewrite show delivery
pause

bold "5. The date doesn't lower the bar"
run run 2027-03-03
expect "$(trial delivery '.standing | "\(.compared) \(.needed) \(.differs | length)"')" "40 100 0" "the requests compared, those needed, and the differences"
note "It's Wednesday, and delivery has had only 40 requests. It needs 100, however close Friday is."
note "So its requests from Monday and Tuesday are sent again, to the old one and the patched one."
run replay delivery
expect "$(trial delivery '.standing | "\(.compared) \(.differs | length)"')" "120 0" "the requests compared, and the differences"
note "That makes 120, and none answered differently."
approve "let the patched delivery take over" "take-over delivery" "The patched delivery is now the one in use."
pause

bold "What just happened"
echo "  Changes to read:        1, with two rules"
echo "  Services patched:       2 of 5, by Wednesday"
echo "  Requests compared:      240, and none answered differently"
echo "  Approved by you:        the rules, and then each service"
echo
echo "  $DEMO_NAME hole     try the hole itself, on the services in use now"
echo "  $DEMO_NAME down     stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/forced-change/docs/deep-dive.md. The rules have a fault that nobody has seen yet. It is caught on Thursday, in the story of the whole week, which starts again from Monday and takes about seven minutes: $DEMO_NAME tour week"
