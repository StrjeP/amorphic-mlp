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

Tells the sixth story, "One late file", in about four minutes, starting from a fresh run (it stops a running demo
and removes what it wrote first). One shop's file is late, and you see what that means to everything that waits on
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
bold "One late file: a narrated tour"
echo
para "You look after a job that runs every night for six shops, and several other jobs now depend on it. The night's sales report needs a file from every shop. The sales of each book need the report. A site that ranks books wants the month's most popular ones by the 3rd. And the accountant needs the month's totals in time to work out the VAT, the tax on what was sold, by the 31st."
echo
para "What happens to all of these when one shop's file is late? Many systems either raise the alarm about everything at once, or say nothing until each job fails in turn. You want neither. You want each job to hear early, and to work out what it means for itself."
echo
para "For each job it is written down what must be done, and by when. That is called its expectation."
echo
dim "Days are simulated: each night's work runs at 02:00, and the post is opened at 06:00. The shops are made up, and played"
dim "by a program of their own. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · What waits on what"
printf '  Starting the app, and running February quietly '
run up
run night 2027-02-01
run books
run popularity agree
run shops
run nights 2027-02-02 2027-02-27
echo "... done"
para "Every shop now owes us a file each night. Each job says only two things: what it waits for, which the demo calls what it rests on, and how long it needs once that is here. Nobody has to draw the whole chain. The system works it out from those whenever you ask. This is the morning of the last Saturday in February:"
echo
ask network 2027-02-27
echo
note "How to read it: each line waits on the one it is set in under, and the last two both wait on the sales by book. \"No later than\" is when it must be done. \"Needs it by\" is the latest that what it waits for can arrive and still leave time to do the work."
echo
note "Look at the last two. They wait for the same nights, but the VAT can wait three weeks longer."
row 1 "five jobs, each waiting on another" "each says only what it waits for"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · Monday: one file is late"
before="$(get /expectations | jq '.mornings | length')"
printf '  Night 2027-02-28 runs at 02:00 the morning after (simulated), with Leeds'"'"' file held back '
run night 2027-02-28 --without leeds
echo "... done"
para "Leeds' file for Sunday hasn't come. So that night's report isn't made yet. It will be late, but it won't go out with a shop missing. What did the system notice that morning?"
echo
post "$before"
echo
para "Now ask what it means for each job:"
echo
ask network 2027-03-01
echo
note "With no word from Leeds, the system allows for the worst: the file might not come before Thursday, the day we would give up on it. The popular books can't wait that long, so they are in danger. The VAT can, so it is still on track. Neither is due yet, so there are two days to do something about it."
row 2 "Leeds' file for Sunday, late" "popular books in danger; the VAT has time"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · Tuesday: Leeds answers"
mornings 2027-03-02
echo
para "Leeds says the file will come on Wednesday morning, which is soon enough. So the popular books are out of danger, a day before the file is here. Had Leeds said Thursday, they would still be in danger. And this is only Leeds' word. If Wednesday morning goes by with no file, the danger is back."
row 3 "Leeds says Wednesday" "out of danger, on Leeds' word"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · Wednesday: it comes"
mornings 2027-03-04
echo
para "The file was checked, Sunday's report was made, and the sales of each book were added up. Then the month's popular books went to the site and the totals to the accountant, with no night missing. Here is how the popular books went, day by day. Each dot is a stage the work has reached, and the expectation is on the right:"
echo
ask progress popular books
echo
note "Sunday's report was late, and the record goes on saying so. The popular books waited for it, and still went out in time. The VAT has weeks to spare."
row 4 "the file comes, and the work goes on" "popular books sent in time, no night missing"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · What did one late file touch?"
run picture 2027-02-28 2027-03-04
para "Here is the same story as pictures, one for each morning that something changed. A solid red arrow means one job's lateness makes the next one late, or puts it in danger. A dashed arrow that ends in a bar means the next one has time to wait, so the trouble stops there. Open this file in your browser:"
echo
note "$RUN_DIR/network.html"
echo
para "Notice how little the system did by itself. It asked Leeds for the file again, and it held Sunday's report until every shop's file was in, because the report's own expectation says to. For the rest, it said what was in danger and why, and left the decision to you."
row 5 "the whole story, morning by morning" "drawn from what was recorded"

# --- Summary -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-44s %s\n' "" "What happened" "What it meant"
printf '%s\n' "${SUMMARY[@]}"
echo
para "One file was late, and every job that waits on it heard the first morning. Each worked out what that meant for itself, from what it waits for and how long it needs. So the same late file put one job in danger and left another with weeks to spare. When Leeds answered, the danger was over, and when the file came, the work went on."
echo
para "To do each step by hand, follow demos/pipeline/docs/guide-one-late-file.md. Its last step has a shop that answers too late. When you're done: $DEMO_NAME down"
echo
para "That is the last story about these shops. The next demo is ./agent-demo tour, from the top of the repository, where the steps are done by an AI."
