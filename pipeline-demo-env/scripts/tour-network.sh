#!/usr/bin/env bash
# tour-network.sh: the data pipeline demo's third act in five panels, narrated in plain words from the reader's side.
# The pipelines rest on each other. One shop's file for the last night of February is late, and the reader sees what it
# touches, which pipelines can wait for it and which can't, and the danger clearing when the file comes. February runs
# quietly first; this act is Sunday 28 February to Thursday 4 March 2027. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour network [--no-pause]

Tells act 3, "One late file", in five panels, in about four minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). One shop's file is late, and you see what that means to each pipeline that rests on
it. Nothing is proposed: you only watch. --no-pause runs straight through.
The full output of each step goes to .run/tour.log.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-pause) PAUSE=false; shift ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
[[ -t 0 && -t 1 ]] || PAUSE=false
for each in jq python3; do
  command -v "$each" >/dev/null || { echo "tour: needs $each on the PATH" >&2; exit 1; }
done

# Runs a demo command, and shows what it says, indented.
ask() {
  local out
  out="$("$DEMO" "$@")" || { red "  $DEMO_NAME $* failed"; exit 1; }
  printf '\n$ %s %s\n%s\n' "$DEMO_NAME" "$*" "$out" >> "$LOG"
  dim "  \$ $DEMO_NAME $*"
  grep -v -e 'can go on without' -e '^Each is under' -e '^What is late is passed' <<<"$out" | cat -s \
    | sed -e '1{/^$/d;}' -e 's/^\(.\)/  \1/' | sed -e '${/^$/d;}'
}

# The mornings since a count: what came, and what was noticed.
post() {
  get /expectations | jq -r --argjson n "$1" '
    def day: strptime("%Y-%m-%d") | mktime | strftime("%A %d %B") | sub(" 0"; " ");
    .mornings[$n:][] | (.day | day) as $d
    | (.came | select(length > 0) | "\($d), in the post: \(join("; "))."), (.noticed[] | "\($d), noticed: \(.).")' \
    | while IFS= read -r l; do note "$l"; done
}

# The mornings up to a day, and what they brought.
mornings() {
  local before
  before="$(get /expectations | jq '.mornings | length')"
  run mornings "$1"
  post "$before"
}

start_fresh

clear 2>/dev/null || true
bold "The data pipeline demo, act 3: one late file"
echo
para "You run a nightly pipeline for six shops, and several more that rest on it. Each night's report needs every shop's file. The sales by book need the report. A popularity site wants the month's best sellers on the 3rd, and the accountant wants the month's totals in time to work out the VAT by the 31st."
echo
para "Each of these is a pipeline of its own, with its own expectation. When one is late, a dashboard tends to turn everything red at once, or to stay green until each thing fails in turn. You want neither. You want each pipeline to hear early, and to work out what it means for itself."
echo
dim "Days are simulated: each night runs at 02:00, and the post is opened at 06:00. The shops are played by a program of"
dim "their own. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · What rests on what"
printf '  Starting the app, and running February quietly '
run up
run night 2027-02-01
run books
run popularity agree
run shops
run nights 2027-02-02 2027-02-27
echo "... done"
para "Every shop now owes a file each night, and each pipeline says what it rests on, and how long it needs once that is there. Nobody holds the whole network: it is worked out from those each time it is asked. This is the morning of the last Saturday:"
echo
ask network 2027-02-27
echo
note "\"Needs it by\" is worked back from each expectation, less the time it needs. The VAT and the popular books rest on the same nights, and the VAT can wait three weeks longer for them."
row 1 "a network of five expectations" "each says only what it rests on"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · Monday: one file is late"
before="$(get /expectations | jq '.mornings | length')"
printf '  Night 2027-02-28 runs at 02:00 the morning after (simulated), with Leeds'"'"' file held back '
run night 2027-02-28 --without leeds
echo "... done"
para "Leeds' file for Sunday hasn't come. The night is held, so the report is late, and nothing short of a shop leaves the building. What did the morning notice?"
echo
post "$before"
echo
para "Now ask what each pipeline makes of it:"
echo
ask network 2027-03-01
echo
note "The popular books and the VAT miss the same night. Only one is in danger, since the VAT has time for it. Neither is due yet, so there are two days to do something."
row 2 "Leeds' file for Sunday, late" "popular books in danger; the VAT has time"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · Tuesday: a word lifts it"
mornings 2027-03-02
echo
para "Leeds says the file will come on Wednesday morning, which is soon enough. Their word is all we have, and the danger is over a day before the file is here. Had they said Thursday, it would have stayed. A word is good until its time is past: if Wednesday morning goes by with nothing here, the danger is back."
row 3 "Leeds says Wednesday" "out of danger, on their word"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Wednesday: it comes"
mornings 2027-03-04
echo
para "The file was checked and the night run, the sales by book added, and the month's popular books and totals went out, all whole. Here is how the popular books went, morning by morning:"
echo
ask progress popular books
echo
note "The night's report stays not met, since it was late. Everything that rested on it and had time for it was met."
row 4 "the file, and everything that waited" "met, whole, in time"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · What did one late file touch?"
run picture 2027-02-28 2027-03-04
para "The same story, drawn: one picture for each morning that something changed. A solid red arrow is lateness that reaches the next pipeline. A dashed one, ended by a bar, is lateness that one has time for, so it goes no further. Open it in your browser:"
echo
note "$RUN_DIR/network.html"
echo
para "Nothing here was told what to do about the late file. The daily report's own specification says to hold it, and the others only say they are at risk. What to do about a risk belongs to each one's specification, like every other action."
row 5 "the network, morning by morning" "drawn from what was recorded"

# --- Summary -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-44s %s\n' "" "What happened" "What each made of it"
printf '%s\n' "${SUMMARY[@]}"
echo
para "One late file reached every pipeline that rests on it, on the morning it was first known. Each worked out for itself what it meant, from what it rests on and how long it needs, so the same lateness put one in danger and left another on track. When the file came, the danger cleared along the way it came."
echo
para "To see a shop whose word is Thursday, follow docs/network-guide.md with --without york. When you're done: $DEMO_NAME down"
