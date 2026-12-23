#!/usr/bin/env bash
# gate.sh: is there enough evidence to go further?
# Passes only if there is at least one comparison, and every compared address pair
# has >= N consecutive matches and 0 mismatches since the last reset (each applied address table resets it).
set -euo pipefail

source "$(dirname "${BASH_SOURCE[0]}")/names.sh"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8080}}"
MIN="${1:-1000}"
[[ "$MIN" =~ ^[0-9]+$ ]] || { echo "usage: ./demo gate [N]" >&2; exit 2; }

evidence="$(curl -fsS "$APP_URL/evidence")" || { echo "Can't tell: cannot read $APP_URL/evidence" >&2; exit 2; }

count="$(jq '.comparisons | length' <<< "$evidence")"
if [[ "$count" -eq 0 ]]; then
  echo "GATE FAILED: nothing has been compared. Either only one version is answering in this step, or no traffic has been sent yet."
  exit 1
fi

echo "To pass, the last $MIN answers compared must all match, and none may have differed since this step began."
echo
jq -r 'def side(a; i): if i then "\(i) (\(a))" else a end;
  .comparisons[] |
  "  \(side(.served; .instances.served)) answered, and \(side(.shadow; .instances.shadow)) was asked too:",
  "    \(.total) compared, \(.matches) matched, \(.mismatches) differed; the last \(.consecutiveMatches) in a row matched"' \
  <<< "$evidence" | plain_names

if jq -e --argjson min "$MIN" 'all(.comparisons[]; .mismatches == 0 and .consecutiveMatches >= $min)' \
     <<< "$evidence" >/dev/null; then
  echo "GATE PASSED"
  exit 0
fi

echo "GATE FAILED"
jq -r '.comparisons[] | select(.lastMismatch != null) | .shadow as $shadow | .served as $served | .lastMismatch |
  "  the last to differ: \(.input.amount) \(.input.from) in \(.input.to). \($served) said \(.servedValue), \($shadow) said \(.shadowValue)  (request \(.requestId))"' \
  <<< "$evidence" | plain_names
exit 1
