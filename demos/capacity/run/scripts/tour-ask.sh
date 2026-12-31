#!/usr/bin/env bash
# tour-ask.sh: the capacity demo's second story, "Ask before you buy": more shops open, old orders move to cheaper storage,
# and the system asks about a folder nobody has described before it proposes buying anything. The reader's answer decides
# whether it buys. It follows on from tour-christmas.sh, whose story runs quietly first. Kept short on purpose: what
# happens, not why. The reasons are in docs/deep-dive.md. Simulated nights run to 2027-09-30. The detail goes to
# .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true
QUICK=""

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour ask [--no-pause] [--quick yes|no]

Tells the second story, "Ask before you buy", in about two minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). See "$DEMO_NAME tour" before it. You approve two changes by pressing Enter, and answer
one question. The story follows your answer.
--no-pause runs straight through, approving every proposal.
--quick answers the question beforehand (with --no-pause it is yes unless you say no).
The full output of each step goes to .run/tour.log.
TEXT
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

start_fresh
clear 2>/dev/null || true
bold "Capacity demo: ask before you buy"
echo
para "It's the new year, and old copies are now cleared out whenever room is needed. Then twelve more shops open. Three times as many orders arrive each night, and orders must be kept for seven years."
echo
dim "New here? See the first story: $DEMO_NAME tour"
dim "The shops and the prices are made up. The files are real, on a disk of 40 MB, small on purpose."
pause

bold "1. The system speaks up again"
printf '  Catching up with the first story '
christmas_approved
run until 2026-12-31
echo "... done"
note "You have finished checking 10 November, so you let that night go. It can now be deleted like the others."
until_night 2027-02-13
s="$(get /standing)"
expect "$(jq -r .fullOn <<<"$s")" 2027-03-19 "the night the disk will be full"
note "The system: even with the old copies cleared, the disk will be full on 19 March. There will be no report the next morning."
pause

bold "2. Old orders move to cheaper storage"
p="$(room_proposed move)"
note "Orders must be kept, so they can't be deleted. But their owner says that after 90 days they needn't be quick to read."
bold "  The system proposes: move orders that are more than 90 days old"
note "$(jq -r "$WORDS"'"Room it makes: \(.bytes | mb), from \(.items | length) nights. Cost: \(.to.monthly | money) a month."' <<<"$p")"
note "Can it be undone: yes, while the disk has room for them."
note "As before, your yes also covers the same again, whenever room is needed."
approve_room "$(jq -r .id <<<"$p")" ", as you are in charge" --always
g="$(get /data/orders/2026-10-01)"
printf '\n$ %s read orders 2026-10-01\n%s\n' "$DEMO_NAME" "$g" >> "$LOG"
expect "$(jq -r .asMoved <<<"$g")" true "the orders are the same after the move"
note "$(jq -r '"Ask for the orders of 1 October by the same name as before, and they still come, exactly the same. It only takes longer: \(.millis / 100 | round / 10) seconds for \(.files | length) files."' <<<"$g")"
pause

bold "3. Nothing is left to delete or move"
until_night 2027-03-18
s="$(get /standing)"
q="$(get /questions | jq -c '.[0] // empty')"
[[ -n "$q" ]] || { red "  The system had nothing to ask. See $LOG"; exit 1; }
note "$(jq -r "$WORDS"'"The system: too little of the disk will be free by \(.tight.on | day), though everything the owners allow is being done."' <<<"$s")"
note "$(jq -r "$WORDS"'"One old folder, exports-old, has never been described: \(.bytes | mb), in \(.items) files. The system could propose more storage now. Instead, it asks you what the folder is."' <<<"$q")"
pause

bold "4. You find out, and answer"
note "The files belong to finance, who must keep them for a year. Only one thing is left to say: must they be quick to read?"
echo
note "yes: finance open them every month. They stay on the disk."
note "no:  hardly anyone opens them. They can move to the cheaper storage too."
if [[ -z "$QUICK" && "$PAUSE" == true ]]; then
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
green "  Written down, with who said so. Nobody will be asked again."
if [[ "$QUICK" == yes ]]; then
  p="$(room_proposed buy)"
  bold "  The system proposes: buy a little more storage"
  note "$(jq -r "$WORDS"'"How much: \(.bytes | mb), the least it is sold in. That is enough for the next year."' <<<"$p")"
  note "$(jq -r "$WORDS"'"Cost: \(.purchase.monthly - .purchase.before | money) more a month. (The prices are invented, and nothing is paid.)"' <<<"$p")"
else
  p="$(room_proposed move)"
  bold "  The system proposes: move that folder to the cheaper storage"
  note "$(jq -r "$WORDS"'"Room it makes: \(.bytes | mb). Cost: \(.to.monthly | money) a month. That is enough for the next year, so there is nothing to buy."' <<<"$p")"
fi
approve_room "$(jq -r .id <<<"$p")" ", as you are in charge"
pause

bold "5. The year ends"
until_night 2027-09-30
disk_tally
expect "$(get /nights | jq -r '"\(map(select(.verdict == "met")) | length) \(length)"')" "365 365" "the reports that arrived"
pause

d="$(get /decisions)"; disk="$(get /disk)"; slower="$(get /slower-storage)"
bold "What just happened"
echo "  Reports missed:         none, all year"
jq -rn --argjson d "$d" --argjson disk "$disk" --argjson slower "$slower" "$WORDS"'
  ($d | map(select(.action == "delete") | .made) | add // 0) as $gone
  | "  Moved, and still kept:  \($slower.usage.used | mb), on cheaper storage",
    "  Deleted:                \($gone | mb), all of it copies past their week",
    "  The disk:               \($disk.size | mb). Keeping everything on it would take \($disk.used + $slower.usage.used + $gone | mb)"'
if [[ "$QUICK" == yes ]]; then echo "  Storage bought:         10.0 MB, after everything else"; else echo "  Storage bought:         none"; fi
echo "  You were asked:         $(jq -r 'map(select(.standing | not)) | length' <<<"$d") times in the year, counting the first story"
echo
echo "  $DEMO_NAME tour ask --quick $([[ "$QUICK" == yes ]] && echo "no " || echo yes)    see how the other answer ends"
echo "  $DEMO_NAME decisions               everything you approved, and what came of it"
echo "  $DEMO_NAME down                    stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/capacity/docs/deep-dive.md. Next, a shortage of memory, which can't be added while a program runs: $DEMO_NAME tour memory"
