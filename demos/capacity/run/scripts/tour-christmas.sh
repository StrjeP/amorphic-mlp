#!/usr/bin/env bash
# tour-christmas.sh: the capacity demo's first story, "Full by Christmas": a disk is filling, the system names the night
# it will be full three weeks ahead, and deletes only what its owner says needn't be kept. Kept short on purpose: what
# happens, not why. The reasons are in docs/deep-dive.md. Simulated nights run from 2026-10-01 to 2026-12-25. The detail
# goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour [--no-pause]

Tells the first story, "Full by Christmas", in about two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). You approve one change by pressing Enter.
--no-pause runs straight through, approving it.
The full output of each step goes to .run/tour.log.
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

start_fresh
clear 2>/dev/null || true
bold "Capacity demo: full by Christmas"
echo
para "Every night the shops' orders arrive, and every morning there is a sales report. Each night also leaves a little more on the disk: the orders, and the copies made while working on them. The report has never been late, so nobody is looking."
echo
dim "The shops are made up, and three months of nights go by in under a minute. The files are real. The disk is a folder that"
dim "refuses to hold more than 40 MB, small on purpose."
pause

bold "1. The system speaks up"
printf '  Starting the app (the first time, Gradle builds it) '
run up
echo "... up"
until_night 2026-12-03
disk_tally
f="$(get /forecast)"
echo "$f" >> "$LOG"
expect "$(jq -r '"\(.now.fullOn) \(.now.nights)"' <<<"$f")" "2026-12-24 21" "the night the disk will be full"
note "The system: the disk will be full in 21 nights, on Christmas Eve. There will be no report the next morning."
jq -r "$WORDS"'.now.size as $size
  | def bar($mark): ([., $size] | min) * 40 / $size | floor | $mark * .;
  (.measured | [.[13], .[27], .[41], .[55], .[-1]][] | "    \(.night)  |\(.used | bar("#"))  \(.used | mb)"),
  (.ahead | [.[6], .[13], .[-1]][] | "    \(.night)  |\(.used | bar("-"))  \(if .used > $size then "full" else (.used | mb) + ", forecast" end)")' <<<"$f"
pause

bold "2. It looks at what the owners have said"
note "Each kind of data has an owner, the team that looks after it. They have written down how long it must be kept:"
get /data | jq -r "$WORDS"'def pad($n): . + " " * ([$n - length, 0] | max);
  .kinds[] | select(.all.bytes > 1000000) | (.dataset | sub("^pkg:dataset/"; "")) as $n
  | "    " + (if $n == "orders" then "orders" | pad(16) elif $n == "working-copies" then "working copies" | pad(16) else "an old folder" | pad(16) end)
    + (.all.bytes | mb | pad(10))
    + (if $n == "orders" then "keep for seven years"
       elif $n == "working-copies" then "keep for a week. They can be made again from the orders"
       else "nobody has said, so it is left alone" end)'
pause

bold "3. It proposes deleting the old copies"
note "Say you're still checking one night by hand, 10 November. So you reserve it, and it can't be deleted until you let it go."
run reserve working-copies 2026-11-10 "still checking it"
p="$(room_proposed delete)"
expect "$(jq -r '[.spared[].item] | unique | join(" ")' <<<"$p")" "2026-11-10" "the night that is left alone"
bold "  The system proposes: delete the working copies that are more than a week old"
note "$(jq -r "$WORDS"'"Room it makes: \(.bytes | mb), from \(.items | length) nights. Left alone: 10 November, which you are using."' <<<"$p")"
note "Can it be undone: no. But they can be made again from the orders."
pause

bold "4. You say yes, and yes to the same again"
note "There will be more of these every week. So this yes also covers old working copies from now on, whenever room is needed. The checks are still made every time, and you can take it back."
approve_room "$(jq -r .id <<<"$p")" " for the reporting team, who own them" --always
disk_tally
pause

bold "5. Christmas Eve is an ordinary night"
until_night 2026-12-25
expect "$(get /nights | jq -r '.[] | select(.night == "2026-12-24") | .verdict')" met "how Christmas Eve went"
note "The report arrived."
disk_tally
pause

bold "What just happened"
echo "  Seen coming:            21 nights ahead"
echo "  Deleted:                $(jq -r "$WORDS"'"\(.items | length) nights of old copies, \(.bytes | mb)"' <<<"$p")"
echo "  Left alone:             the night you were using, and everything that must be kept"
echo "  Reports missed:         none, out of $(get /nights | jq length)"
echo "  Storage bought:         none"
echo
echo "  $DEMO_NAME read working-copies 2026-10-01    ask for a night that was deleted"
echo "  $DEMO_NAME down                              stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/capacity/docs/deep-dive.md. The disk will fill again. For that, and the rest of the year: $DEMO_NAME tour storage"
