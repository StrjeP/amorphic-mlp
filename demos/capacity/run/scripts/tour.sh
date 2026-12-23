#!/usr/bin/env bash
# tour.sh: the capacity demo's storage story in seven panels, narrated in plain words from the reader's side. The
# reader is in charge of a nightly report that works, on a disk that is slowly filling. The governor sees it three
# weeks ahead and makes room with the cheapest thing the data's owners allow: delete, move, ask, and buy last.
# Simulated nights run from 2026-10-01 to 2027-09-30. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true
QUICK=""

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour [--no-pause] [--quick yes|no]
       $DEMO_NAME tour memory, for the second story (--help says more)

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

# How the report and the disk have fared so far.
tally() {
  get /nights | jq -r '(map(select(.verdict == "met")) | length) as $met
    | "The report so far: \($met) of \(length) mornings" + (if $met == length then ", none missed." else "." end)' \
    | while IFS= read -r l; do note "$l"; done
  get /disk | jq -r "$WORDS"'(.used * 40 / .size | floor) as $n
    | "  The disk: [" + ("#" * $n // "") + ("." * (40 - $n) // "") + "] \(.used | mb) of \(.size | mb)"'
}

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

start_fresh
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
dim "The shops and the prices are made up, and a year of nights goes by in about a minute. The files are real. The disk is a"
dim "folder that refuses to hold more than 40 MB, small on purpose. The full output is in .run/tour.log."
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
para "Every morning is fine. But each night leaves about 0.4 MB behind: the orders themselves, and the copies made on the way to the report, which are called working copies. The system has been measuring that."
row 1 "63 nights run, and nothing looks wrong" "each night leaves 0.4 MB behind"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · Seen three weeks ahead"
para "Nobody has to notice. One part of the system, called the governor, watches what each night adds, and proposes what to do about it. After tonight it has something to say."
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
para "The governor doesn't reach for a bigger disk. Each kind of data has an owner, the team that looks after it, and the owner has written down how long it must be kept and how quick it must be to read. That is kept in the system's catalogue:"
get /data | jq -r "$WORDS"'.kinds[] | select(.all.bytes > 1000000) | (.dataset | sub("^pkg:dataset/"; "")) as $n
  | "  \($n): \(.all.bytes | mb). " + (if $n == "orders" then "Keep for 7 years, and quick to read for the first 90 days."
      elif $n == "working-copies" then "Keep for 7 days. They can be made again from the orders."
      else "Nobody has said, so it is left alone." end)'
echo
para "The working copies are only needed for a week, and most are older than that. But say you're still checking one night by hand, 10 November. So you reserve it, which means it can't be deleted until you let it go."
run reserve working-copies 2026-11-10 "still checking it"
p="$(proposed delete)"
bold "  The governor proposes: delete the old working copies"
note "$(jq -r "$WORDS"'"What: \(.items | length) nights, \(.items[0] | day) to \(.items[-1] | day). Room it makes: \(.bytes | mb)."' <<<"$p")"
note "$(jq -r "$WORDS"'"Left alone: " + (.spared | map(.item | day) | unique | join(", ")) + ", which you reserved. Nothing else uses any of them."' <<<"$p")"
note "Can it be undone: no. But they can be made again from the orders."
para "There will be more of these every week. So approve this kind of change from now on, whenever room is needed. The same checks run every time, and you can take it back."
approve "$(jq -r .id <<<"$p")" " for the reporting team, who own them" --always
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
para "From now on, old copies are deleted whenever room is needed, without asking you. On 25 January twelve more shops open. Three times as many orders arrive each night, and orders must be kept for seven years."
until_night 2027-02-13
s="$(get /standing)"
note "$(jq -r "$WORDS"'"The governor: even with the old copies deleted once they are a week old, less than a tenth of the disk will be free on \(.shortOn | day), and it will be full on \(.fullOn | day)."' <<<"$s")"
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
  note "yes: the accountants open them every month, so they must be quick to read. They stay on the disk."
  note "no:  hardly anyone opens them, so they can be slow. They can move to the cheaper storage."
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
  para "So they stay where they are. Nothing more can be deleted or moved, so only now does the governor propose to buy anything."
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
rows

printf '\n$ %s decisions\n' "$DEMO_NAME" >> "$LOG"; "$DEMO" decisions >> "$LOG" 2>&1
d="$(get /decisions)"
disk="$(get /disk)"
slower="$(get /slower-storage)"
bold "What you wanted"
get /nights | jq -r '(map(select(.verdict == "met")) | length) as $met
  | "  1. The report never misses its morning: it arrived \($met) times out of \(length)."'
note "2. Nothing is lost that somebody needed: every deletion was one its owner allowed, checked for anyone still using it, and recorded."
jq -r --argjson disk "$disk" --argjson slower "$slower" "$WORDS"'
  (map(select(.action == "delete") | .made) | add // 0) as $gone
  | "  3. You pay for no more than you need: the disk holds \($disk.size | mb). Keeping everything on it would take \($disk.used + $slower.usage.used + $gone | mb)."' <<<"$d"
echo
jq -r '"You were asked \(map(select(.standing | not)) | length) times in a year. \(map(select(.standing)) | length) more changes were made without asking, because you had said yes to their kind."' <<<"$d" \
  | while IFS= read -r l; do para "$l"; done
echo
para "What saved the money was the data's owners saying what they need."
echo
para "To see every decision: $DEMO_NAME decisions. To do each step by hand, follow demos/capacity/docs/guide.md. When you're done: $DEMO_NAME down"

if [[ "$PAUSE" == true ]]; then
  echo
  para "There is a second story, about five minutes long: a program that runs short of memory."
  read -r -p "Go on to it? It starts afresh. (yes or no) " said || said=no
  case "$said" in [Yy]|[Yy][Ee][Ss]) exec "$(dirname "${BASH_SOURCE[0]}")/tour-memory.sh" ;; esac
fi
echo
para "The second story, where a program runs short of memory, is $DEMO_NAME tour memory. The next demo is ./forced-change-demo tour, from the top of the repository, where a change has to be made by a date."
