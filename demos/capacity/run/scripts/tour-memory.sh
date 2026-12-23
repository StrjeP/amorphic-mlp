#!/usr/bin/env bash
# tour-memory.sh: the capacity demo's memory story in five panels, narrated in plain words from the reader's side. A
# second report starts, and its program needs more memory every night. The governor sees it three weeks ahead, and has
# a replacement run beside the program in use, and prove itself, before it takes over: a leaner program first, or if the
# reader says no, a bigger one. The storage story runs quietly first, to 13 February 2027. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true
LEANER=""

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour memory [--no-pause] [--leaner yes|no]

Tells the memory story in five panels, in about five minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). A new report's program is running short of memory. You choose the way out, and the story
follows your answer.
--no-pause runs straight through, approving every proposal.
--leaner answers the question beforehand (with --no-pause it is yes unless you say no).
The full output of each step goes to .run/tour.log.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    --leaner)
      case "${2:-}" in yes|no) LEANER="$2" ;; *) usage >&2; exit 1 ;; esac
      shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false
command -v jq >/dev/null || { echo "tour: needs jq on the PATH" >&2; exit 1; }

# How the customers' report has fared, and the memory its program holds.
tally() {
  get /nights | jq -r 'map(select(.customers)) | (map(select(.customers.verdict == "met")) | length) as $met
    | "The customers'"'"' report so far: \($met) of \(length) mornings" + (if $met == length then ", none missed." else "." end)' \
    | while IFS= read -r l; do note "$l"; done
  get /memory | jq -r "$WORDS"'.now | select(.held) | (.held * 40 / .limit | floor) as $n
    | "  Its memory: [" + ("#" * $n // "") + ("." * (40 - $n) // "") + "] \(.held | mb) of \(.limit | mb)"'
}

# What is proposed now, which must be what the story expects.
proposed() {
  local p
  p="$(get /programs | jq -c --arg id "$1" '[.proposals[] | select(.id == $id)][0] // empty')"
  if [[ -z "$p" ]]; then
    red "  The governor didn't propose $1. See $LOG" >&2
    get /programs >> "$LOG"
    exit 1
  fi
  printf '%s' "$p"
}

approve() {
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve, as you are in charge"
  else
    dim "  (approved, as you are in charge: --no-pause approves every proposal)"
  fi
  run approve "$1"
  green "  $2"
}

start_fresh
clear 2>/dev/null || true
bold "Running short of memory: a narrated tour"
echo
para "You're in charge of a nightly sales report. The first story was about the disk, where files are kept. This one is about memory, which a program uses only while it runs. A program that needs more than it is allowed is stopped, and its work is lost."
echo
para "A disk can simply be made bigger. Memory can't be added to a program that is already running, so the program has to be replaced. You want three things from that:"
echo
note "1. The report never misses its morning."
note "2. Nobody ever gets a different report because of it."
note "3. You pay for no more than you need."
echo
dim "The shops and the prices are made up. The programs are real, and so is the limit: Java stops a program that needs"
dim "more. The first story's nights run quietly first, which takes about a minute. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · One more report"
printf '  Starting the app (the first time, Gradle builds it) '
run up
echo "... up"
printf '  The first story runs quietly, up to 13 February 2027 '
run until 2026-12-03
run approve delete-working-copies-to-2026-11-26 --always
run until 2027-02-13
run approve move-orders-to-2026-11-15 --always
run answer exports-old --owner finance --what "Old exports. Hardly anyone opens them." --keep "1 year" --quick no
echo "... done"
para "Twelve more shops opened in January, so three times as many orders arrive each night. Marketing asks for one more report each morning: what each customer has spent over the last 90 days."
run start customer-spend
run run
n="$(get /nights | jq -c '.[-1].customers')"
note "It starts on the night of 14 February, and works the first time. The three who spent most:"
{ echo "customer,orders,spent"; tail -n +2 "$RUN_DIR/records/disk/$(jq -r .report <<<"$n")" | sort -t, -k3 -rn | sed -n 1,3p; } | column -t -s, | sed 's/^/    /'
note "$(jq -r "$WORDS"'"Its program reads all 90 days of orders into memory at once, and held \(.held | mb). It may use 160 MB, so nobody gives it a thought."' <<<"$n")"
row 1 "a second report started" "its program held $(jq -r "$WORDS"'.held | mb' <<<"$n") of 160 MB"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · Seen three weeks ahead"
until_night 2027-03-08
f="$(get /memory)"
echo "$f" >> "$LOG"
para "Each night the oldest of the 90 days drops out and a new one comes in, with three times as many orders. So the program needs a little more memory every night. The governor, the part of the system that watches for shortages and proposes what to do, has been measuring that."
note "$(jq -r "$WORDS"'"The governor: less than a tenth of its memory will be free on \(.now.tightOn | day), \(.now.nights) nights from now. Soon after that the program runs out, and there is no report."' <<<"$f")"
jq -r "$WORDS"'.now.limit as $size
  | def bar($mark): ([., $size] | min) * 40 / $size | floor | $mark * .;
  (.measured | [.[0], .[7], .[14], .[-1]][] | "    \(.night)  |\(.used | bar("#"))  \(.used | mb)"),
  (.ahead | [.[6], .[13], .[-1]][] | "    \(.night)  |\(.used | bar("-"))  \(.used | mb), forecast")' <<<"$f"
note "It names the night when too little is left to be safe. The program fails some nights after that, and nobody can say which to the day, because Java can't use the very last of its memory."
row 2 "too little memory to spare on $(jq -r "$WORDS"'.now.tightOn | day' <<<"$f")" "named $(jq -r '.now.nights' <<<"$f") nights ahead"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · Beside it, not instead of it"
p="$(proposed try-leaner-program)"
para "The governor starts with the cheapest way out. There is another version of the program, which reads one order at a time and keeps only each customer's total. It should make the same report in far less memory."
echo
para "That is only a claim. So the governor proposes to run it beside the one in use for seven nights. People still get the report from the program they know, and each night the two reports are compared."
if [[ -z "$LEANER" && "$PAUSE" == true ]]; then
  echo
  note "yes: try the leaner program. It costs nothing more, but it is new."
  note "no:  keep the program you know, and give it more memory. That costs more each month."
  while [[ -z "$LEANER" ]]; do
    printf '\n'
    read -r -p "Try the leaner program? (yes or no) " said
    case "$said" in
      [Yy]|[Yy][Ee][Ss]) LEANER=yes ;;
      [Nn]|[Nn][Oo]) LEANER=no ;;
      *) echo "Type yes or no." ;;
    esac
  done
else
  LEANER="${LEANER:-yes}"
  dim "  (try the leaner program? answered $LEANER)"
fi
if [[ "$LEANER" == yes ]]; then
  which=leaner
  run approve try-leaner-program
  green "  On trial from tonight."
else
  which=bigger
  run decline try-leaner-program "I would rather keep the program we know"
  green "  Turned down, and recorded. The governor offers the next way out."
  p="$(proposed try-bigger-program)"
  bold "  The governor proposes: try a bigger program beside the one in use"
  note "$(jq -r "$WORDS"'"How much: \(.limit | mb). Once all 90 days are as busy as the last week, it needs \(.needed | mb) to keep a tenth free. Memory is sold 20 MB at a time."' <<<"$p")"
  note "$(jq -r "$WORDS"'"Cost: \(.monthly - .before | money) more a month, \(.monthly | money) instead of \(.before | money). The prices are invented, and nothing is paid."' <<<"$p")"
  note "It is the same program, but it has to prove itself all the same."
  approve try-bigger-program "On trial from tonight."
fi
until_night 2027-03-15
t="$(get /programs | jq -c '.trial')"
note "$(jq -r "$WORDS"'"Seven nights on: \(.matched) of \(.needs) reports were exactly the same. The \(.option | ascii_downcase) program held \(.held | mb) at most, and the one in use \(.current | mb)."' <<<"$t")"
[[ "$which" == leaner ]] || note "They need the same for now. The difference is how much more there is to come: one may use 160 MB, and the other $(jq -r "$WORDS"'.limit | mb' <<<"$p")."
row 3 "the $which program ran beside the one in use" "$(jq -r '"\(.matched) of \(.needs) reports exactly the same"' <<<"$t")"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Now it may take over"
p="$(proposed "switch-to-$which-program")"
echo "$p" >> "$LOG"
bold "  The governor proposes: let the $which program take over"
note "The evidence: $(jq -r '.trial.matched' <<<"$p") nights, and the same report every time."
note "What changes for the people who read it: nothing."
approve "switch-to-$which-program" "Approved. It makes the report from tonight, and the other one stops."
until_night 2027-03-18
# The disk needs the exports moved about now, as in the first story.
m="$(get /proposals | jq -r '[.[] | select(.action == "move")][0].id // empty')"
[[ -z "$m" ]] || run approve "$m"
tally
row 4 "the $which program took over" "you approved it, on the evidence"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · The night that would have failed"
para "Left alone, the first program runs out of memory on the night of 12 April. The guide shows how to see that for yourself."
until_night 2027-05-31
note "$(get /nights | jq -r 'map(select(.night == "2027-04-12"))[0].customers | if .verdict == "met" then "That night was an ordinary night. The report arrived." else "That night failed: \(.failure)" end')"
tally
f="$(get /memory)"
if [[ "$which" == leaner ]]; then
  note "It barely uses any. More orders no longer mean more memory."
else
  note "$(jq -r "$WORDS"'"It went on growing until all 90 days were busy ones, and then it stopped, at \(.now.held | mb). The size the governor worked out in March was enough."' <<<"$f")"
fi
row 5 "12 April was an ordinary night" "it holds $(jq -r "$WORDS"'"\(.now.held | mb) of \(.now.limit | mb)"' <<<"$f")"

# --- The end -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-46s %s\n' "" "What was done" "What the evidence said"
rows
printf '\n$ %s decisions\n' "$DEMO_NAME" >> "$LOG"; "$DEMO" decisions >> "$LOG" 2>&1
bold "What you wanted"
get /nights | jq -r 'map(select(.customers)) | (map(select(.customers.verdict == "met")) | length) as $met
  | "  1. The report never misses its morning: it arrived \($met) times out of \(length)."'
note "2. Nobody ever gets a different report because of it: the new program made the same one $(jq -r '.matched' <<<"$t") nights out of $(jq -r '.needs' <<<"$t") before anybody was given it."
if [[ "$which" == leaner ]]; then
  note "3. You pay for no more than you need: a bigger program would have cost about £2 more each month. This one costs nothing more."
else
  note "3. You pay for no more than you need: $(jq -r "$WORDS"'"\(.trial.option | ascii_downcase) by 40 MB, and \(.monthly - .before | money) more a month"' <<<"$p"), the least that is enough."
fi
echo
if [[ "$which" == leaner ]]; then
  para "It looked as if the program needed more memory. What it needed was a different way of doing the work."
else
  para "It works, and you pay for it each month. Say yes to the leaner program, and the same report needs a fraction of the memory."
fi
echo
para "To see the other way out: $DEMO_NAME tour memory --leaner $([[ "$which" == leaner ]] && echo no || echo yes). To see every decision: $DEMO_NAME decisions. To do each step by hand, follow demos/capacity/docs/guide.md. When you're done: $DEMO_NAME down"
echo
para "The next demo is ./forced-change-demo tour, from the top of the repository, where a change has to be made by a date."
