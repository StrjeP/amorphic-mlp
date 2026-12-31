# tour-lib.sh: what the agent demo's tours share. Sourced by them, never run.

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8300}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
LOG="$RUN_DIR/tour.log"

bold()  { printf '\n\033[1m%s\033[0m\n' "$*"; }
dim()   { printf '\033[2m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
red()   { printf '\033[31m%s\033[0m\n' "$*"; }
para()  { printf '%s\n' "$*" | fold -s -w 100 | sed 's/ *$//'; }
note()  { printf '%s\n' "$*" | fold -s -w 96 | sed -e 's/ *$//' -e '1s/^/  /' -e '2,$s/^/    /'; }
quoted() { fold -s -w 92 | sed -e 's/ *$//' -e 's/^/    | /'; }

pause() {
  if [[ "$PAUSE" == true ]]; then
    printf '\n'
    read -r -p "${1:-Press Enter to go on} (Ctrl-C to stop) " _
  fi
}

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

WORDS='
def said: .decision + (if .clause then ", clause \(.clause)" else ", naming no clause" end);
def thousand: . * 100 | round | "$\(. / 100 | floor).\(. % 100 | tostring | if length == 1 then "0" + . else . end)";
def pounds: . * 100 | round | "£\(. / 100 | floor)" + (if . % 100 == 0 then "" else "." + (. % 100 | tostring | if length == 1 then "0" + . else . end) end);
def lost: [.slices[].lost[]];
def gained: [.slices[].gained[]];
def plural($one; $many): if . == 1 then "1 \($one)" else "\(.) \($many)" end;
'

# One version in the workshop (policy@1.4), or two judged together (policy-1.6-and-draft-1.2), as the governor sees it now.
finding() {
  get /candidates | jq -c --arg v "$1" '[.[] | select(if .together then $v == (.together.versions | map(capture("/(?<n>[^/?@]+)@(?<v>[^?]+)") | "\(.n)-\(.v)") | join("-and-")) else (.candidate | startswith("pkg:support/" + $v)) end)][0]'
}

# Approves a proposal when the reader says so. Stops if the governor didn't make it.
approve() {
  local id="$1" as="${2:-}" who="" got
  got="$( (get /candidates; get /wants) | jq -rs --arg id "$id" '[.[][] | .proposal // empty | select(.id == $id)] | length')"
  if [[ "$got" == 0 ]]; then
    red "  The governor didn't propose $id. See $LOG"
    "$DEMO" candidates >> "$LOG" 2>&1 || true
    exit 1
  fi
  case "$as" in
    finance) who=" for finance, whose rules they are" ;;
    data) who=" for the data team, whose two steps it uses" ;;
  esac
  if [[ "$PAUSE" == true ]]; then
    pause "Press Enter to approve$who"
  else
    dim "  (approved$who: --no-pause approves every proposal)"
  fi
  if [[ -n "$as" ]]; then run approve "$id" --as "$as"; else run approve "$id"; fi
  case "$id" in
    try-*) green "  Approved: it is on trial. Customers still get today's answers." ;;
    publish-*) green "  Approved: it is released. Customers get its answers from now on." ;;
    *) green "  Approved. Customers see no change yet." ;;
  esac
}

# Shows one live ticket and its two answers, and asks the reader which is right. CHOSE keeps what they said.
CHOSE=""
choose() {
  local ticket="$1" rule="$2" t word=""
  t="$(get "/live/$ticket")"
  printf '\n  A customer writes (%s):\n\n' "$ticket"
  jq -r '.ticket.message' <<<"$t" | sed '/^$/d' | quoted
  printf '\n'
  jq -r "$WORDS"'.ticket.order as $o | "The shop'\''s record: " + ([$o.items[] | .name + ", \(.price | pounds)" + (if .sale then ", bought in a sale" else "" end)] | join("; ")) + ". "
    + (if $o.delivered then "Delivered \($o.delivered), and the customer wrote \(.days) days later." else "It was due on \($o.promised), and hasn'\''t arrived." end)' <<<"$t" \
    | while IFS= read -r l; do note "$l"; done
  printf '\n'
  note "Today's answer: $(jq -r "$WORDS"'.answers.served | said' <<<"$t")"
  jq -r '.answers.served.reply' <<<"$t" | sed '/^$/d' | quoted
  printf '\n'
  note "The new version's answer: $(jq -r "$WORDS"'.answers.beside | said' <<<"$t")"
  jq -r '.answers.beside.reply' <<<"$t" | sed '/^$/d' | quoted
  printf '\n'
  note "$rule"
  if [[ "$PAUSE" == true ]]; then
    while [[ -z "$word" ]]; do
      printf '\n'
      read -r -p "Which is right? (new, old or both) " word
      case "$word" in new|old|both) ;; *) echo "Type new, old or both."; word="" ;; esac
    done
  else
    word=new
    dim "  (which is right? answered new)"
  fi
  CHOSE="$word"
  run live "$ticket" "$word"
  if [[ "$word" == old ]]; then
    note "Then this version stops here. One customer answered worse is enough, and the governor now proposes to end the trial."
    note "To let the story go on, the tour changes that to new. It is recorded as the tour's word, not yours."
    DEMO_APPROVER="the tour" run live "$ticket" new
  else
    green "  Noted."
  fi
}

# Tickets read by the demo's author beforehand, so that the reader isn't asked about each.
read_before() {
  local pair
  for pair in "$@"; do DEMO_APPROVER="the demo's author" run live "${pair%%=*}" "${pair##*=}"; done
}

# How customers are answered now: how many right, how many wrong promises, and the cost of a thousand.
stand() {
  jq -r --argjson wants "$(get /wants)" "$WORDS"'"\([.slices[].right] | add) \($wants[0].mistakes // [] | length) \(.dollars * 1000 | thousand)"' <<<"$(get /evals)"
}

# Stops the tour when the demo didn't do what the next line is about to say it did.
expect() {
  [[ "$1" == "$2" ]] || { red "  That isn't what should have happened: $3 (got $1, not $2). See $LOG"; exit 1; }
}

# With --no-pause nobody is asked, so what is approved is recorded as the tour's word, and not yours.
who_approves() {
  AGREED="you agreed" APPROVERS="you, and finance, whose rules they are"
  [[ "$PAUSE" == true ]] && return
  export DEMO_APPROVER="${DEMO_APPROVER:-the tour}"
  AGREED="--no-pause approved it" APPROVERS="nobody: --no-pause did, for you and for finance"
}

# Stops a running demo, removes what it wrote, and begins a new log. Asks first if somebody approved things in it.
start_fresh() {
  if [[ "$PAUSE" == true && -s "$RUN_DIR/records/decisions.jsonl" ]]; then
    echo "You approved things in this demo before ($(grep -c . "$RUN_DIR/records/decisions.jsonl") so far). The tour starts afresh, and removes them."
    pause "Press Enter to remove them and start"
  fi
  "$DEMO" down >/dev/null 2>&1 || true
  if curl -fsS -m 2 "$APP_URL/actuator/health" >/dev/null 2>&1; then
    red "Something else is answering at $APP_URL, so the tour can't start fresh. Stop it, or set APP_PORT to another port." >&2
    exit 1
  fi
  mkdir -p "$RUN_DIR"
  : > "$LOG"
  clear 2>/dev/null || true
  who_approves
}

# The first story, without a word: three prompts from the refiner, and the last of them on trial.
story_one() {
  run up
  run refine
  run refine
  run refine
  run approve try-policy-1.6-and-draft-1.2
}

# The second story, without a word: seven live tickets judged as the tour judges them, and the new version released.
story_two() {
  run live
  read_before L-005=new L-002=new L-003=new L-012=both L-014=new L-015=new L-019=new
  run approve publish-policy-1.6-and-draft-1.2
}

# The third story, without a word: the refund check asked for, built twice, tried and released.
story_three() {
  run approve want-policy-checked
  run approve build-refund-rule --as finance
  run deliver
  run deliver
  run approve try-refund-rule-1.1
  run live
  run approve publish-refund-rule-1.1 --as finance
}
