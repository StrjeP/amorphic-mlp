#!/usr/bin/env bash
# tour.sh: the capacity demo's storage story in seven panels, narrated in plain words from the reader's side. The
# reader is in charge of a nightly report that works, on a disk that is slowly filling. The governor sees it three
# weeks ahead and makes room with the cheapest thing the data's owners allow: delete, move, ask, and buy last.
# Simulated nights run from 2026-10-01 to 2027-09-30. The detail goes to .run/tour.log.
set -euo pipefail

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8400}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
LOG="$RUN_DIR/tour.log"
PAUSE=true
QUICK=""

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour [--no-pause] [--quick yes|no]

Tells the storage story in seven panels, in about five minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). You are in charge: the governor sees the disk filling and proposes what to do, and
you approve each thing by pressing Enter. It asks you one real question, and the story follows your answer.
--no-pause runs straight through, approving every proposal.
--quick answers the question beforehand (with --no-pause it is yes unless you say no).
The full output of each step goes to .run/tour.log.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    --quick)
      case "${2:-}" in yes|no) QUICK="$2" ;; *) usage >&2; exit 1 ;; esac
      shift 2 ;;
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

WORDS='
def mb: (. / 100000 | round) as $t | "\($t / 10 | floor).\($t % 10) MB";
def day: strptime("%Y-%m-%d") | strftime("%e %B %Y") | ltrimstr(" ");
def money: . * 100 | round | if . < 1 then "less than a penny" elif . == 1 then "1 penny" elif . < 100 then "\(.) pence"
  else "£\(. / 100 | floor).\(. % 100 | tostring | if length == 1 then "0" + . else . end)" end;
'

# Runs a demo command with its output in the log. On failure, shows the end of the log and stops.
run() {
  printf '\n$ %s %s\n' "$DEMO_NAME" "$*" >> "$LOG"
  if ! "$DEMO" "$@" >> "$LOG" 2>&1; then
    red "  $DEMO_NAME $* failed. The end of $LOG:"
    tail -15 "$LOG" | sed 's/^/    /'
    exit 1
  fi
}

get() { curl -fsS "$APP_URL$1"; }

# Runs every night up to one, quietly, and says so in a line.
until_night() {
  printf '  Every night runs, up to %s ' "$(jq -rn --arg d "$1" "$WORDS"'$d | day')"
  run until "$1"
  echo "... done"
}

# How the report and the disk have fared so far.
tally() {
  get /nights | jq -r '(map(select(.verdict == "met")) | length) as $met
    | "The report so far: \($met) of \(length) mornings" + (if $met == length then ", none missed." else "." end)' \
    | while IFS= read -r l; do note "$l"; done
  get /disk | jq -r "$WORDS"'(.used * 40 / .size | floor) as $n
    | "  The disk: [" + ("#" * $n // "") + ("." * (40 - $n) // "") + "] \(.used | mb) of \(.size | mb)"'
}

SUMMARY=()
row() { SUMMARY+=("$(printf '  %-3s %-46s %s' "$1" "$2" "$3")"); }

# The id of what is proposed now, which must be of the kind the story expects.
proposed() {
  local p
  p="$(get /proposals | jq -c --arg a "$1" '[.[] | select(.action == $a)][0] // empty')"
  if [[ -z "$p" ]]; then
    red "  The governor didn't propose to $1 anything. See $LOG" >&2
    get /proposals >> "$LOG"
    exit 1
  fi
  printf '%s' "$p"
}

# Approves a proposal when the reader says so. Anything after the id goes to approve.
approve() {
  local id="$1" who="$2"
  shift 2
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve$who"
  else
    dim "  (approved$who: --no-pause approves every proposal)"
  fi
  run approve "$id" "$@"
  get /decisions | jq -r "$WORDS"'map(select(.standing | not))[-1]
    | "  Approved. Room promised: \(.promised | mb). Room made: \(.made | mb)."' | while IFS= read -r l; do green "$l"; done
}

"$DEMO" down >/dev/null 2>&1 || true
if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
  red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
  exit 1
fi
mkdir -p "$RUN_DIR"
: > "$LOG"

clear 2>/dev/null || true
bold "Making room: a narrated tour"
echo
para "You've just taken charge of a system that works. Every night the shops' orders arrive, and by 07:00 there is a sales report. Nobody has any complaints."
echo
para "The disk it all runs on is slowly filling, and nobody is looking. The usual answer is an alarm at 90%, and a bigger disk. You want something better:"
echo
note "1. The report never misses its morning."
note "2. Nothing is lost that somebody needed."
note "3. You pay for no more than you need."
echo
dim "The shops and the prices are invented, and a year of nights takes about a minute. The files are real, on a"
dim "disk of 40 MB, small on purpose. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · All is well, for now"
printf '  Starting the app (the first time, Gradle builds it) '
run up
echo "... up"
run run
n="$(get /nights)"
note "The first night, $(jq -r "$WORDS"'.[0].night | day' <<<"$n"). The report arrived:"
column -t -s, "$RUN_DIR/records/disk/$(jq -r '.[0].report' <<<"$n")" | sed 's/^/    /'
until_night 2026-12-02
tally
para "Every morning is fine. But each night leaves about 0.4 MB behind: the orders, and the copies made on the way to the report. The system has been measuring that."
row 1 "63 nights run, and nothing looks wrong" "each night leaves 0.4 MB behind"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · Seen three weeks ahead"
until_night 2026-12-03
f="$(get /forecast)"
echo "$f" >> "$LOG"
on="$(jq -r "$WORDS"'.now.fullOn | day' <<<"$f")"
note "$(jq -r "$WORDS"'"The governor: the disk will be full on the night of \(.now.fullOn | day), \(.now.nights) nights from now. There will be no report the next morning."' <<<"$f")"
note "$(jq -r '"It drew a straight line through the last \(.now.over) nights. You could check it with a ruler:"' <<<"$f")"
jq -r "$WORDS"'.now.size as $size
  | def bar($mark): ([., $size] | min) * 40 / $size | floor | $mark * .;
  (.measured | [.[13], .[27], .[41], .[55], .[-1]][] | "    \(.night)  |\(.used | bar("#"))  \(.used | mb)"),
  (.ahead | [.[6], .[13], .[-1]][] | "    \(.night)  |\(.used | bar("-"))  \(if .used > $size then "full" else (.used | mb) + ", forecast" end)")' <<<"$f"
note "That is Christmas Eve, so nobody would have been looking."
row 2 "the disk will be full on $on" "named 21 nights ahead"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · What may go, goes"
para "It doesn't reach for a bigger disk. Each kind of data has an owner, who has said in the catalogue what it needs:"
get /data | jq -r "$WORDS"'.kinds[] | select(.all.bytes > 1000000) | (.dataset | sub("^pkg:dataset/"; "")) as $n
  | "  \($n): \(.all.bytes | mb). " + (if $n == "orders" then "Keep for 7 years, and quick to read for the first 90 days."
      elif $n == "working-copies" then "Keep for 7 days. They can be made again from the orders."
      else "Nobody has said, so it is left alone." end)'
echo
para "Say you're still checking one night by hand, 10 November. So you reserve it."
run reserve working-copies 2026-11-10 "still checking it"
p="$(proposed delete)"
bold "  The governor proposes: delete the old working copies"
note "$(jq -r "$WORDS"'"What: \(.items | length) nights, \(.items[0] | day) to \(.items[-1] | day). Room it makes: \(.bytes | mb)."' <<<"$p")"
note "$(jq -r "$WORDS"'"Left alone: " + (.spared | map(.item | day) | unique | join(", ")) + ", which you reserved. Nothing else uses any of them."' <<<"$p")"
note "Can it be undone: no. But they can be made again from the orders."
para "There will be more of these every week. So approve this kind of change from now on, whenever room is needed. The same checks run every time, and you can take it back."
approve "$(jq -r .id <<<"$p")" " as reporting, who owns them" --always
tally
row 3 "$(jq -r "$WORDS"'.bytes | mb' <<<"$p") of old copies deleted" "the night you reserved is still there"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Did it work?"
g="$(get /data/working-copies/2026-10-01)"
note "$(jq -r "$WORDS"'"Ask for a deleted night, and you are told what became of it: \(.gone.bytes / 1000 | round) KB, deleted after \(.gone.after | day), approved by \(.gone.by). " + (if .sourceKept then "The orders it was made from are still here." else "" end)' <<<"$g")"
printf '\n$ %s read working-copies 2026-10-01\n%s\n' "$DEMO_NAME" "$g" >> "$LOG"
note "You finish checking 10 November, and release it."
run release working-copies 2026-11-10
until_night 2026-12-25
note "$(get /nights | jq -r 'map(select(.night == "2026-12-24"))[0] | if .verdict == "met" then "The night that would have failed, Christmas Eve, was an ordinary night. The report arrived." else "Christmas Eve failed: \(.failure)" end')"
tally
row 4 "Christmas Eve was an ordinary night" "it made the room it promised"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · The business grows"
para "On 25 January twelve more shops open. Three times as many orders arrive each night, and orders must be kept for seven years."
until_night 2027-02-13
s="$(get /standing)"
note "$(jq -r "$WORDS"'"The governor: even with old copies deleted as they come of age, less than a tenth of the disk will be free on \(.shortOn | day), and it will be full on \(.fullOn | day)."' <<<"$s")"
p="$(proposed move)"
bold "  The governor proposes: move the oldest orders to slower, cheaper storage"
note "Why these: their owner says orders needn't be quick to read after 90 days."
note "$(jq -r "$WORDS"'"What: \(.items | length) nights of orders. Room it makes: \(.bytes | mb). Cost: \(.to.monthly | money) a month."' <<<"$p")"
note "Can it be undone: yes, while the disk has room for them."
para "Again, approve this kind of change from now on."
approve "$(jq -r .id <<<"$p")" ", as you are in charge" --always
g="$(get /data/orders/2026-10-01)"
printf '\n$ %s read orders 2026-10-01\n%s\n' "$DEMO_NAME" "$g" >> "$LOG"
note "$(jq -r '"Ask for the orders of 1 October by the same name as before, and they still come" + (if .asMoved then ", exactly the same" else ", but NOT the same" end) + ". It only takes longer: \(.millis / 100 | round / 10) seconds for \(.files | length) files."' <<<"$g")"
tally
row 5 "old orders moved to cheaper storage" "same name, same content, only slower"
pause

# --- Panel 6 -------------------------------------------------------------------------------
bold "6 · Nobody has said"
until_night 2027-03-18
note "$(get /standing | jq -r "$WORDS"'"The governor: less than a tenth of the disk will be free on \(.tight.on | day), and everything the owners allow is already being done."')"
q="$(get /questions | jq -c '.[0] // empty')"
[[ -n "$q" ]] || { red "  The governor had nothing to ask. See $LOG"; exit 1; }
para "$(jq -r "$WORDS"'"There is a folder called exports-old: \(.bytes | mb), in \(.items) files. Nobody has ever said what it is, so it can'"'"'t be moved or deleted. The governor doesn'"'"'t guess. It asks."' <<<"$q")"
echo
para "You find out: they are old exports that belong to finance, and must be kept for a year. One thing is left for you to decide."
if [[ -z "$QUICK" && "$PAUSE" == true ]]; then
  echo
  note "yes: the accountants open them every month, so they must be quick to read."
  note "no:  hardly anyone opens them, so they can be slow."
  while [[ -z "$QUICK" ]]; do
    printf '\n'
    read -r -p "Must they be quick to read? (yes or no) " said
    case "$said" in
      [Yy]|[Yy][Ee][Ss]) QUICK=yes ;;
      [Nn]|[Nn][Oo]) QUICK=no ;;
      *) echo "Type yes or no." ;;
    esac
  done
else
  QUICK="${QUICK:-yes}"
  dim "  (must they be quick to read? answered $QUICK)"
fi
if [[ "$QUICK" == yes ]]; then what="Old exports. The accountants open them every month."; else what="Old exports. Hardly anyone opens them."; fi
run answer exports-old --owner finance --what "$what" --keep "1 year" --quick "$QUICK"
green "  Recorded in the catalogue, with who said so. Nobody will be asked again."
row 6 "asked what exports-old is" "your answer: $([[ "$QUICK" == yes ]] && echo "keep, and quick to read" || echo "keep, and it can be slow")"
pause

# --- Panel 7 -------------------------------------------------------------------------------
if [[ "$QUICK" == yes ]]; then
  bold "7 · Buying, last and least"
  para "So they stay where they are. Nothing more can be deleted or moved, and only now is there something to buy."
  p="$(proposed buy)"
  bold "  The governor proposes: buy a little more storage"
  note "$(jq -r "$WORDS"'"How much: \(.bytes | mb). The disk must hold \(.purchase.needed | mb) to keep a tenth free for the next year, and storage is sold \(.purchase.step | mb) at a time."' <<<"$p")"
  note "$(jq -r "$WORDS"'"Cost: \(.purchase.monthly - .purchase.before | money) more a month, \(.purchase.monthly | money) instead of \(.purchase.before | money). The prices are invented, and nothing is paid."' <<<"$p")"
  approve "$(jq -r .id <<<"$p")" ", as you are in charge"
  row 7 "10 MB of storage bought" "the least that lasts a year"
else
  bold "7 · Nothing to buy"
  para "So they can go where the old orders went. Your answer made room that was there all along."
  p="$(proposed move)"
  bold "  The governor proposes: move exports-old to slower, cheaper storage"
  note "$(jq -r "$WORDS"'"What: \(.items | length) files. Room it makes: \(.bytes | mb). Cost: \(.to.monthly | money) a month. No more storage is needed."' <<<"$p")"
  approve "$(jq -r .id <<<"$p")" ", as you are in charge"
  row 7 "exports-old moved, and nothing bought" "your answer made the room"
fi
until_night 2027-09-30
tally

# --- The end -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-46s %s\n' "" "What was done" "What the evidence said"
for r in "${SUMMARY[@]}"; do echo "$r"; done

printf '\n$ %s decisions\n' "$DEMO_NAME" >> "$LOG"; "$DEMO" decisions >> "$LOG" 2>&1
d="$(get /decisions)"
disk="$(get /disk)"
slower="$(get /slower-storage)"
bold "What you wanted"
get /nights | jq -r '(map(select(.verdict == "met")) | length) as $met
  | "  1. The report never misses its morning: it arrived \($met) times out of \(length)."'
note "2. Nothing is lost that somebody needed: every deletion was one its owner allowed, checked for anyone still using it, and left a line saying what went."
jq -r --argjson disk "$disk" --argjson slower "$slower" "$WORDS"'
  (map(select(.action == "delete") | .made) | add // 0) as $gone
  | "  3. You pay for no more than you need: the disk holds \($disk.size | mb). Keeping everything on it would take \($disk.used + $slower.usage.used + $gone | mb)."' <<<"$d"
echo
jq -r '"You were asked \(map(select(.standing | not)) | length) times in a year. \(map(select(.standing)) | length) more changes were made without asking, because you had said yes to their kind."' <<<"$d" \
  | while IFS= read -r l; do para "$l"; done
echo
para "What saved the money was the data's owners saying what they need."
echo
dim "To do each step by hand, follow docs/capacity-guide.md. To look around now: $DEMO_NAME decisions."
dim "To stop it: $DEMO_NAME down."
