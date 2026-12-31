#!/usr/bin/env bash
# tour-show.sh: the forced change demo's fourth and last story, "Can you show it?": a year later, every change is made
# again from the records and compared, and then once more after somebody has altered one word in the recorded rules. The
# first three stories run quietly first. Only this run's own copy of the records is altered, and it is put back. Kept
# short on purpose: the reasons are in docs/deep-dive.md. The detail goes to .run/tour.log.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour show [--no-pause]

Tells the last story, "Can you show it?", in about two minutes, starting from a fresh run (it stops a running demo and
removes what it wrote first). See "$DEMO_NAME tour friday" before it. There is nothing to approve.
--no-pause runs straight through.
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

RECORDED="$RUN_DIR/records/rewrites.jsonl"

# Stops the app and starts it again, so that it reads its records afresh. What it wrote is kept.
restart() {
  local pid
  pid="$(cat "$RUN_DIR/app.pid")"
  kill "$pid"
  while kill -0 "$pid" 2>/dev/null; do sleep 0.2; done
  run up
}

# Makes every change again, and leaves what was found in AUDIT.
check() {
  AUDIT="$(curl -fsS -X POST "$APP_URL/audit")"
  printf '%s\n' "$AUDIT" >> "$LOG"
}
same() { jq -r '"\([.uses[] | select(.same)] | length) of \(.uses | length)"' <<<"$AUDIT"; }

# What the check found, for one version of the rules.
results() {
  jq -r --arg v "$1" '.uses[] | select(.rewrite | endswith("@" + $v))
    | "    \(.service | . + " " * (12 - length)) that week \(.logged[:8])   now \(.again[:8])   " + (if .same then "the same" else "NOT THE SAME" end)' <<<"$AUDIT"
}

start_fresh
clear 2>/dev/null || true
bold "Forced change demo: can you show it?"
echo
para "An AI wrote a change as two rules, and ordinary software used them to patch four services. One rule was wrong, and was corrected. A fifth service went back to an older version."
echo
para "A year has passed. Somebody asks what the AI changed that week, who allowed it, and how you know. Asking the AI again would prove nothing, because it might answer differently."
echo
dim "New here? The first story is $DEMO_NAME tour"
dim "The shop and the library are invented. The AI's work is real, and was recorded beforehand: no AI is called."
pause

bold "1. You open the record"
printf '  Catching up with the first three stories '
run up
monday_to_wednesday
thursday
friday
echo "... done"
echo
show took | sed -n '/^  *checkout  /,/^$/p' | grep -E ' (patched on|went back) '
echo
check
expect "$(jq -r '[.uses[] | .rewrite[-3:] + " " + .state + " " + .allowed.by] | unique | join(", ")' <<<"$AUDIT")" "1.0 withdrawn $WHO, 1.1 approved $WHO" "who approved each version of the rules"
note "The rules were approved too, by $WHO, on Monday 1 March. They were withdrawn on Thursday, because a return that should have been allowed was refused. The corrected ones were approved the same day."
pause

bold "2. Every change is made again"
note "The rules are run on the original code, and each result is compared with the one written down that week. Each code below stands for one result, and any change at all would give another code."
expect "$(same)" "8 of 8" "how many changes came out the same"
echo
echo "  The first rules:"
results 1.0
echo "  The corrected rules:"
results 1.1
echo
note "All eight are exactly the same."
pause

bold "3. Somebody changes one word"
note "Suppose that somebody alters the recorded rules, so that dates are read with the month first:"
cp "$RECORDED" "$RUN_DIR/rewrites.kept"
expect "$(grep -c DAY_FIRST "$RECORDED")" 1 "how often the recorded rules say to read the day first"
sed 's/DAY_FIRST/MONTH_FIRST/' "$RUN_DIR/rewrites.kept" > "$RECORDED"
echo
echo "    - DAY_FIRST"
echo "    + MONTH_FIRST"
echo
printf '  Starting again, and making every change once more '
restart
check
echo "... done"
expect "$(jq -r '[.uses[] | select(.same | not) | .service] | sort | join(" ")' <<<"$AUDIT") $(jq -r '.unexplained | sort | join(" ")' <<<"$AUDIT")" "gift-cards returns gift-cards returns" "the services that no longer match"
echo
results 1.1 | while IFS= read -r line; do if [[ "$line" == *"NOT THE SAME" ]]; then red "$line"; else echo "$line"; fi; done
echo
note "As they are in use now, those two services weren't made by these rules. So something has been altered. The other two never read a date that a person wrote, so that word makes no difference to them."
pause

bold "4. The word is put back"
mv "$RUN_DIR/rewrites.kept" "$RECORDED"
restart
check
expect "$(same)" "8 of 8" "how many changes came out the same"
note "All eight match again."
note "The check has a limit. If somebody had changed your name in the record, it wouldn't have noticed, because the records aren't signed."
pause

bold "5. The hole is tried once more"
h="$(curl -fsS -X POST "$APP_URL/hole/long-dates")"
printf '%s\n' "$h" >> "$LOG"
expect "$(jq -r '"\(.tried | length) \([.tried[] | select(.stuck)] | length)"' <<<"$h")" "5 0" "how many services were asked the very long date, and how many got stuck"
note "This needs no records at all. The five services that had the library are asked for a date 60 digits long. All five refuse it at once."
pause

bold "What just happened"
echo "  Made again:             8 changes, and 8 exactly the same"
echo "  One word altered:       caught, and both services named"
echo "  Who, when and why:      on record, but not signed"
echo "  The hole:               closed everywhere"
echo
echo "  $DEMO_NAME audit    make every change again yourself"
echo "  $DEMO_NAME down     stop, and clear up"
echo
para "To see why each step works, read the deep dive: demos/forced-change/docs/deep-dive.md. That is the last story of the last demo. docs/README.md says what else there is to read."
