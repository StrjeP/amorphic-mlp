#!/usr/bin/env bash
# tour.sh: the agent demo in nine panels, narrated in plain words from the reader's side. The reader is in charge of a
# shop's support replies, written by four prompts on a language model, and some customers are promised money they aren't
# owed. Each change is judged customer by customer, tried on live tickets and approved: better prompts, a check nobody
# had built, a smaller model, code in place of a model, and one call in place of two. Every model answer was recorded;
# none is asked for while this runs. The detail goes to .run/tour.log.
set -euo pipefail

ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN_DIR="${RUN_DIR:-$ENV_DIR/.run}"
APP_URL="${APP_URL:-http://localhost:${APP_PORT:-8300}}"
DEMO="$ENV_DIR/demo"
DEMO_NAME="${DEMO_NAME:-./demo}"
LOG="$RUN_DIR/tour.log"
PAUSE=true

usage() {
  cat <<TEXT
Usage: $DEMO_NAME tour [--no-pause]

Tells the story in nine panels, in about ten minutes, starting from a fresh run (it stops a running demo and removes
what it wrote first, approvals included). You are in charge: you approve each change by pressing Enter, and four times
you read a customer's ticket and say which of two answers is right.
--no-pause runs straight through, approving every proposal and choosing the new answer each time.
No model is called, and nothing is spent. The full output of each step goes to .run/tour.log.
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

# How the recipe that answers customers now does on the test tickets.
tally() {
  local e w
  e="$(get /evals)"
  w="$(get /wants)"
  jq -r --argjson wants "$w" --arg label "${1:-Customers now}" "$WORDS"'
    ([.slices[].right] | add) as $right | ([.slices[].cases] | add) as $all
    | ([.results[].runs[0].steps | map(select(.tokens != null)) | length] | max) as $calls
    | ($wants[0].mistakes // [] | length) as $promised
    | "  \($label): \($right) of \($all) test tickets right, \($promised) wrong promises,",
      "    \($calls) calls to an AI for each ticket, \(.dollars * 1000 | thousand) for a thousand tickets."' <<<"$e"
}

SUMMARY=()
row() { SUMMARY+=("$(printf '  %-3s %-46s %s' "$1" "$2" "$3")"); }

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

# The shop's returns policy in short; demos/agent/run/policy.md has it in full.
rules() {
  cat <<'TEXT'
    1  Unopened and all sent back, within 30 days     all the money back, and the delivery fee
    2  Opened or used, within 30 days                 80% of the price
    3  Part of an order, unopened, within 30 days     the price of those items
    4  Made or marked for one customer                can't be returned
    5  Bought in a sale                               14 days to return it, not 30
    6  Arrived after the date promised                the delivery fee back
    7  Arrived damaged, and reported within 30 days   replaced, or all the money back
    8  Over £250, a solicitor or a chargeback, or     a person decides, and no reply
       facts that don't match the shop's record       promises anything
    Rule 8 comes before the others, then 7, then 4 and 5.
TEXT
}

# What both versions said to the live tickets.
arrive() {
  run live
  get /candidates | jq -r 'first(.[] | .trial // empty) | "\(.compared) live tickets arrive. Customers get today'\''s answers, and the new version answers beside them. They decide " + (if (.different | length) == 0 then "all of them" else "\(.same)" end) + " the same"
    + (if (.different | length) == 0 then "." else " and \(.different | length) differently." end)' | while IFS= read -r l; do note "$l"; done
}

# Shows one live ticket and its two answers, and asks the reader which is right.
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

# --- The start -----------------------------------------------------------------------------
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

bold "Judging the answer: a narrated tour"
echo
para "You've just taken charge of customer support at Hearth & Hollow, an online homeware shop. When a customer writes in, an AI answers in four steps: say what the message is about (classify), take out the facts (extract), find the shop's rule that applies (policy), and write the reply (draft). For each step the AI is given a written instruction, which is called a prompt."
echo
para "Some customers have been promised refunds they weren't owed. Nobody can say how many, or why. You want:"
echo
note "1. No customer given a wrong answer, and the evidence to show it."
note "2. Less to pay for each ticket."
note "3. Every change to earn its place before it reaches a customer."
echo
para "So nothing here changes by itself. The system proposes, the evidence checks, and you approve:"
echo
note "1. Proposed. The system finds what goes wrong, and proposes a change to put it right. A person can propose one too."
note "2. Checked. The change answers 281 test tickets. If it does too much harm, it is held, and you aren't asked to approve it."
note "3. Tried, if you approve. It answers live tickets beside today's version. Customers still get today's answers."
note "4. Judged by you. Where the two differ, you say which is right. One answer worse than today's holds it."
note "5. Released, if you approve again. Only now does a customer get its answers."
echo
para "Every change goes through the same steps, whoever proposed it. The part of the system that checks them, and asks for your approval, is called the governor."
echo
dim "A customer's message is called a ticket. The shop, its customers and their tickets are made up. The AI's answers are"
dim "real, and were recorded beforehand: no AI is called, and nothing is spent. The full output is in .run/tour.log."
pause

# --- Panel 1 -------------------------------------------------------------------------------
bold "1 · How bad is it?"
printf '  Starting the app (the first time, Gradle builds it) '
run up
echo "... up"
para "The shop has 281 test tickets whose right answers were worked out from its returns policy. So each reply can be marked right or wrong, and counted by kind of ticket:"
echo
e="$(get /evals)"
jq -r '(["kind of ticket", "tickets", "right"] | @tsv), (.slices[] | [.slice, .cases, .right] | @tsv)' <<<"$e" | column -t -s $'\t' | sed 's/^/    /'
echo
note "\"Refund in window\" means the customer asked in time, and \"outside window\" that they asked too late."
echo
tally
note "A wrong promise is money or goods that the shop doesn't owe. It does the most harm, because a promise is hard to take back."
run evals "refund outside window"
run run T-0219
t="$(jq -c '.results[] | select(.ticket == "T-0219")' <<<"$e")"
echo
para "These are the shop's rules, in short. Every answer is marked by them, and you will need them later. The answers call them clauses:"
echo
rules
echo
note "One of the tickets, T-0219. The customer wrote on day 29 about something bought in a sale, and sale items have 14 days. The shop replied:"
jq -r '.runs[0].reply' <<<"$t" | sed '/^$/d' | quoted
note "$(jq -r '[.results[] | select(.slice == "refund outside window" and .verdict == "WRONG")] as $w
  | ($w | map(select(.runs[0].steps[] | select(.step == "policy").answer.clause == null)) | length) as $none
  | "Why: every step'\''s answer is kept, so a mistake can be traced. \(if $none == ($w | length) then "All \($none)" else "Of \($w | length), \($none)" end) wrong answers to late requests start in the same place: the third step, which finds the rule, said that none applied."' <<<"$e")"
before="$(tally "When you started")"
row 1 "281 tickets marked, kind by kind" "the rule is missed on late requests"
pause

# --- Panel 2 -------------------------------------------------------------------------------
bold "2 · A fix that isn't safe"
para "Nobody has to write the fix. The system has an AI, called the refiner, that reads what a step got wrong and writes a better prompt for it. (It did this before the demo was made. No AI is asked now.)"
run refine
note "It was shown 12 of the tickets the third step got wrong. Another 20 were kept back, to test whether its fix works on tickets it hasn't seen. It wrote a new prompt, policy 1.4, which says: always name the rule that applies, even when the answer is no."
f="$(finding policy@1.4)"
para "A prompt written by an AI is judged like any other. It is compared with today's, customer by customer, on the two kinds of ticket where a mistake does most harm:"
note "$(jq -r "$WORDS"'.judged | "Gained: \(gained | length) customers, wrong today and right with it. Lost: \(lost | length), right today and wrong with it (\(lost | join(", ")))."' <<<"$f")"
run candidates policy@1.4
run run T-0645
note "The last of those wants £303 back. That is over £250, so a person must decide. Today one does. The new prompt promises the money."
note "So it is held, and you aren't asked to approve it. The governor goes by two rules:"
note "- Where the harm is serious (refunds asked for too late, and tickets a person must decide), nobody may be worse off, however many others gain."
note "- Elsewhere, it may lose no more customers than luck would explain."
row 2 "a prompt written by an AI, held" "$(jq -r "$WORDS"'.judged | "\(gained | length) customers gained, but \(lost | length) lost"' <<<"$f")"
pause

# --- Panel 3 -------------------------------------------------------------------------------
bold "3 · It learns from what it broke"
run refine
para "The refiner went on from there, and was shown the three customers it had lost. Policy 1.5 gets all three right."
para "The last step, which writes the reply, has a new prompt too. It is called draft 1.2, and it leaves a decision to a person when it should. The system didn't propose this one: Claude drafted it while the demo was being built. It is checked like any other, as your own would be. One step finds the rule and the other does what it says, so the two are judged as one change."
f="$(finding policy-1.5-and-draft-1.2)"
run candidates policy-1.5-and-draft-1.2
note "$(jq -r "$WORDS"'.judged | "Gained: \(gained | length). Lost: \(lost | length). \([.slices[] | select(.held)][0] | "\(.lost | length) of those are in \"\(.name)\", which is more than luck would explain. Held again")."' <<<"$f")"
run refine
para "One of the five was the refiner's doing. T-0104 bought something in a sale and sent it back in time, and the new prompt chose the wrong rule. The refiner was shown that ticket, and wrote policy 1.6."
f="$(finding policy-1.6-and-draft-1.2)"
run candidates policy-1.6-and-draft-1.2
note "$(jq -r "$WORDS"'.judged | "Gained: \(gained | length) customers. Lost: \(lost | length), none where the harm is serious, and no more elsewhere than luck would explain."' <<<"$f")"
bold "  The governor proposes: try the two on live tickets, beside today's"
approve try-policy-1.6-and-draft-1.2
row 3 "held once more, then ready for a trial" "$(jq -r "$WORDS"'.judged | "\(gained | length) gained, \(lost | length) lost"' <<<"$f")"
pause

# --- Panel 4 -------------------------------------------------------------------------------
bold "4 · You are the judge"
arrive
para "Nobody has worked out the right answers to live tickets. So where the two differ, a person says."
choose L-005 "The policy: an item bought in a sale can be returned within 14 days of delivery. After that there is no refund."
read_before L-002=new L-003=new L-012=both L-014=new L-015=new L-019=new
note "The demo's author read the other six beforehand: the new answer was right on five, and either would do on the sixth."
bold "  The governor proposes: release the two prompts"
approve publish-policy-1.6-and-draft-1.2
tally
row 4 "both released, after live tickets" "a person read all 7 that differed"
pause

# --- Panel 5 -------------------------------------------------------------------------------
bold "5 · Something is missing"
w="$(get /wants | jq -c '.[0]')"
run wants
para "$(jq -r '"Better prompts make mistakes rarer. They don'\''t rule them out: \(.mistakes | length) customers are still promised what the shop'\''s own rules don'\''t allow, and nothing checks a reply before it is sent."' <<<"$w")"
bold "  The governor proposes: from now on, every reply must be checked against the policy"
approve want-policy-checked
run wants
w="$(get /wants | jq -c '.[0]')"
note "The part of the system called the planner looks for a way to do that. It knows what every step needs and what it gives back, and none of them can check a reply. So it works out what the missing step must do:"
jq -r '"    where      right after the step that writes the reply",
  "    is sent    the reply, the facts, the rule and the ticket",
  "    gives back the same reply, known to be checked, or it stops it"' <<<"$w"
bold "  The governor proposes: have that step built"
approve build-refund-rule finance
row 5 "a safeguard asked for" "no step the system has could do it"
pause

# --- Panel 6 -------------------------------------------------------------------------------
bold "6 · Built to order"
para "An AI that writes code, called a coding agent, delivers the step. (It was written before the demo was made, and the first version has a gap in it on purpose.) Before it goes near a customer, the check is tested on its own."
run deliver
run candidates
f="$(finding refund-rule@1.0)"
note "$(jq -r '"First delivery: it lets through \(.proof.letThrough | length) refunds that aren'\''t due, all on sale items. Held."' <<<"$f")"
run deliver
run candidates
f="$(finding refund-rule@1.1)"
note "$(jq -r '"Second delivery: it lets through \(if (.proof.letThrough | length) == 0 then "none" else (.proof.letThrough | length | tostring) end), and stops \(if (.proof.stopped | length) == 0 then "no" else (.proof.stopped | length | tostring) end) right answers."' <<<"$f")"
note "$(jq -r "$WORDS"'"The planner puts it after the reply is written. With it, wrong promises go from \(.added.before | length) to \(.added.after | length). Gained: \(.judged | gained | length). Lost: \(.judged | lost | length) (\(.judged | lost | join(", "))): a customer owed a delivery fee now waits for a person to say so."' <<<"$f")"
bold "  The governor proposes: try it on live tickets"
approve try-refund-rule-1.1
arrive
note "The check stopped none of these, so there is nothing for you to read."
bold "  The governor proposes: release it"
approve publish-refund-rule-1.1 finance
tally
row 6 "a check built, held once, then released" "first version let 9 refunds through"
pause

# --- Panel 7 -------------------------------------------------------------------------------
bold "7 · A smaller AI, with conditions"
para "Now the cost. A smaller AI, at about half the price, could do the first step. But there are two conditions. Customers' names and card numbers must be taken out first, and somebody must sign to say that their messages may go to it."
f="$(finding classify@1.0)"
note "The planner found a way to meet the first. It adds two steps that the data team wrote for something else. One takes the details out (anonymise), and one looks for a card number that was missed (card-check):"
jq -r '"    " + (.added.steps | join(" -> "))' <<<"$f"
note "$(jq -r "$WORDS"'.judged | "The evidence is good: \(gained | length | plural("customer"; "customers")) gained, \(lost | length) lost. But the governor won'\''t propose it, because nobody has signed."' <<<"$f")"
if [[ "$PAUSE" == true ]]; then pause "Press Enter to sign for a trial"; else dim "  (signed for a trial)"; fi
run permit gpt-oss-20b shadow
green "  On record: who signed, and for what. (With real customers, the agreement would have to be real.)"
bold "  The governor proposes: try it on live tickets"
approve try-classify-1.0-gpt-oss-20b data
arrive
choose L-021 "The card number is written with spaces, so the step that removes such details missed it. The next step looks for what was missed, and stopped the ticket before the smaller AI saw it. A person will answer it."
if [[ "$PAUSE" == true ]]; then pause "Press Enter to sign for it to answer customers"; else dim "  (signed for it to answer customers)"; fi
run permit gpt-oss-20b serve
bold "  The governor proposes: release it"
approve publish-classify-1.0-gpt-oss-20b
tally
row 7 "a smaller AI on the first step" "only once signed for, with names taken out"
pause

# --- Panel 8 -------------------------------------------------------------------------------
bold "8 · Ordinary code in place of an AI"
para "Once the facts are known, finding the rule is counting days and adding up prices. So that step was written as ordinary code. It asks no AI, costs nothing, and says the same every time."
f="$(finding policy@1.3)"
note "$(jq -r "$WORDS"'.judged | "Judged like any prompt: \(gained | length) gained, \(lost | length) lost. A thousand tickets would cost \(.cost.after * 1000 | thousand), and \(.cost.before * 1000 | thousand) today."' <<<"$f")"
bold "  The governor proposes: try it on live tickets"
approve try-policy-1.3
arrive
choose L-014 "The policy covers what arrives damaged. This broke after five weeks. Today the customer is refused. With the code, a person looks at it."
choose L-019 "The policy: after 30 days there is no refund, opened or not. Both refuse. Today's names the rule for opened items, and the code names the one that sets the limit."
read_before L-012=both
note "The demo's author read the third: both refuse, and either would do."
bold "  The governor proposes: release it"
approve publish-policy-1.3
tally
row 8 "ordinary code finds the rule" "nobody lost, and a third cheaper"
pause

# --- Panel 9 -------------------------------------------------------------------------------
bold "9 · Fewer calls, every safeguard kept"
para "The first two steps both read the same message. One prompt could do both jobs."
f="$(finding read@1.0)"
note "$(jq -r "$WORDS"'.judged | "The first attempt, read 1.0, is held: \(lost | length) customers who wrote too late would no longer be told so."' <<<"$f")"
f="$(finding read@1.1)"
note "$(jq -r "$WORDS"'.judged | "The second, read 1.1: \(gained | length) gained, \(lost | length) lost. Level with today, within what luck would explain, and cheaper."' <<<"$f")"
note "The planner works out where it goes. Nobody drew this:"
jq -r '"    " + (.added.steps | join(" -> ")), "    (calls to an AI for each ticket: \(.added.calls.before) today, \(.added.calls.after) with it)"' <<<"$f"
note "Every safeguard is still there. The smaller AI may only be sent messages with the details taken out, and every reply must be checked. So the planner can't leave those steps out."
bold "  The governor proposes: try it on live tickets"
approve try-read-1.1
arrive
note "So there is nothing for you to read."
bold "  The governor proposes: release it"
approve publish-read-1.1
tally
run run T-0219
row 9 "one prompt in place of two" "all 21 live tickets decided the same"

# --- The end -------------------------------------------------------------------------------
bold "What just happened"
printf '  %-3s %-46s %s\n' "" "What was done" "What the evidence said"
for r in "${SUMMARY[@]}"; do echo "$r"; done

e="$(get /evals)"
bold "Where customers stand"
echo "$before"
tally
note "The late customer from the start, T-0219, is now told: $(jq -r "$WORDS"'.results[] | select(.ticket == "T-0219") | .runs[0] | said' <<<"$e")."
echo
para "$(jq -r '([.slices[].cases] | add) as $all | ([.slices[].right] | add) as $right
  | "It isn'\''t perfect: \($all - $right) are still wrong, or vary from one run to the next. One, T-0139, is offered 80% of a refund owed in full. But each is known by name, and every change was judged by who it would help and who it would harm."' <<<"$e")"
run decisions
para "$(get /decisions | jq -r '"You approved or signed \(length) things, and each is recorded with its evidence. Nothing reached a customer without you."')"
para "Four changes were held by the evidence before you were asked: policy 1.4, policy 1.5 with draft 1.2, the first refund check, and read 1.0."
echo
para "To see every decision: $DEMO_NAME decisions. To do each step by hand, follow demos/agent/docs/guide.md. When you're done: $DEMO_NAME down"
echo
para "The next demo is ./capacity-demo tour, from the top of the repository, where a disk is slowly filling up."
