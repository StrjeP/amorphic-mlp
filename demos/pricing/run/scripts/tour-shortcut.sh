#!/usr/bin/env bash
# tour-shortcut.sh: the pricing demo's second story, "A shortcut nobody designed". It starts where the first story
# (tour.sh) ends, with one Java app. The team has added a part that nothing uses. The planner works out a cheaper way to
# value an account with it, which is proved beside the one in use and then takes its place.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/tour-lib.sh"

usage() {
  cat <<EOF
Usage: $DEMO_NAME tour shortcut [--no-pause]

Tells the second story, "A shortcut nobody designed", in about two minutes (longer the first time, while Docker builds).
It starts where "$DEMO_NAME tour" ends, and you don't have to run that first. The system finds a cheaper way to value an
account, and you approve comparing it and then using it, by pressing Enter.
--no-pause runs straight through, approving every proposal.
It always starts afresh, clearing away any earlier run. The full output of each step goes to .run/tour.log.
EOF
}
options "$@"

start_afresh
bold "Pricing demo: a shortcut nobody designed"
echo
para "You run one Java app. It quotes prices to customers, and it works out what each customer's account is worth."
echo
para "One rule: no customer gets a wrong figure. Quotes and account reports run all the way through, and every one is checked."
echo
dim "The first run takes a few minutes longer, while Docker builds."
pause

run step 4
start_flow
start_reports
# Enough calls for the system to say anything at all.
run traffic --requests 200
printf '\n  Running now: only the app\n'
tally
echo
para "To value an account, the app asks for a price for each holding that isn't in dollars. The more a customer holds, the more it asks."
printf '\n$ ./demo report A-2002\n' >> "$LOG"
r="$(curl -fsS "$APP_URL/accounts/A-2002/value?currency=USD" -H "X-Request-Id: tour-shortcut")"; echo "$r" >> "$LOG"
# One call to load the holdings, one for each conversion, and one to add them up.
others="$(jq '[.positions[] | select(.convertedBy != null)] | length' <<< "$r")"
calls=$((others + 2))
printf '    A pension fund has %s holdings, %s of them not in dollars: %s USD, in %s calls\n' \
  "$(jq '.positions | length' <<< "$r")" "$others" "$(jq -r .total <<< "$r")" "$calls"
pause
echo
para "The team has added a converter that takes a whole list at once, but nothing uses it. You ask the system for a better way, and it works one out:"
printf '\n$ ./demo plan account-value\n' >> "$LOG"
p="$(curl -fsS -X POST "$APP_URL/planner/plans/account-value")"; echo "$p" >> "$LOG"
[[ "$(jq -r '.plan.steps | length' <<< "$p")" == 3 ]] || { red "  The planner found no 3-step plan. See $LOG"; exit 1; }
note "Load the holdings, convert them all at once, add them up. That is 3 calls, however many holdings there are."
tally

propose_and_approve "compare the new way with the one in use, on every report"
reports 75
recipe_checks
tally

propose_and_approve "use the new way for every account"
reports 10
printf '\n$ ./demo report A-2002\n' >> "$LOG"
r="$(curl -fsS "$APP_URL/accounts/A-2002/value?currency=USD" -H "X-Request-Id: tour-shortcut-done")"; echo "$r" >> "$LOG"
[[ "$(jq -r .outcome <<< "$r")" == *account-value@1.1 ]] || { red "  The new way isn't in use. See $LOG"; exit 1; }
printf '    The pension fund: %s USD, in 3 calls\n' "$(jq -r .total <<< "$r")"
tally

# --- Summary -------------------------------------------------------------------------------
summary
echo "  Found by the system: 3 calls to value the pension fund, not $calls. Nobody designed it"
awk '{ n[$1]++ } END { printf "  Customers got:       %d account reports and %d quotes, %d wrong\n", n["report-right"] + n["report-wrong"], n["right"] + n["wrong"], n["wrong"] + n["report-wrong"] }' "$COUNTS"
curl -fsS "$APP_URL/decisions" | jq -r --arg by "$DEMO_APPROVER" '
  "  Approved by:         \($by), \(map(select(.how == "approved")) | length) times: to compare it, and to use it",
  "                       Every step is on record, with its evidence"'
what_next
