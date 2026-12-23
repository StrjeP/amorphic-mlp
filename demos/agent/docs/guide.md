# The agent demo: a step-by-step guide

You have just taken charge of customer support at Hearth & Hollow, an online homeware shop. When a customer writes in, an
AI answers in four steps, and the last one writes the reply. Some customers have been promised refunds they weren't owed.
Nobody can say how many, or why.

New here? [The demo's short page](../README.md) takes five minutes, and says what this is about.

This guide takes you from there to better and cheaper answers, one command at a time. You will see the system:

1. count what goes wrong, and trace it to the step that caused it;
2. have an AI write a fix, hold it because it harms three customers, and have it try again;
3. ask you which answer is right, where two versions disagree on a live ticket;
4. ask for a safeguard that nobody had built, and test it when it comes;
5. move to a smaller AI, then to ordinary code, then to fewer steps, and keep every safeguard.

Allow about 30 minutes, or eight for the [four short tours](#the-short-version-four-narrated-tours). Every output below is real,
captured on 22 December 2026, and some show only the part that matters (`...` marks what is left out). Yours will match,
apart from the times, because **no AI is called**: every answer was recorded beforehand, so nothing is spent. For the why
behind it, read [the deep dive](deep-dive.md) or [the article](article.md).

A customer's message is called a ticket. The four steps that answer one are:

| Step | What it does |
|---|---|
| `classify` | Says what the message is about |
| `extract` | Takes out the facts |
| `policy` | Finds the shop's rule that applies |
| `draft` | Makes the decision and writes the reply |

For each, the AI is given a written instruction, called a **prompt**. Better prompts are most of what changes here.

## Who decides

Nothing here changes by itself. The system proposes, the evidence checks, and you approve:

1. **Proposed.** The system finds what goes wrong, and proposes a change to put it right. A person can propose one too.
2. **Checked.** The change answers 281 test tickets. If it does too much harm, it is held, and you aren't asked to approve it.
3. **Tried, if you approve.** It answers live tickets beside today's version. Customers still get today's answers.
4. **Judged by you.** Where the two differ, you say which is right. One answer worse than today's holds it.
5. **Released, if you approve again.** Only now does a customer get its answers.

The part of the system that checks each change, and asks for your approval, is called the **governor**. It makes no
difference to it who proposed a change. In section 3, a prompt that came from outside the system is judged together
with one of the system's own, and by the same rules. One that you wrote would be judged in the same way.

Every answer is marked by the shop's own rules, which you will need when you judge. In short:

| Clause | When | What the customer gets |
|---|---|---|
| 1 | Unopened and all sent back, within 30 days | All the money back, and the delivery fee |
| 2 | Opened or used, within 30 days | 80% of the price |
| 3 | Part of an order, unopened, within 30 days | The price of those items |
| 4 | Made or marked for one customer | It can't be returned |
| 5 | Bought in a sale | 14 days to return it, not 30 |
| 6 | Arrived after the date promised | The delivery fee back |
| 7 | Arrived damaged, and reported within 30 days | A replacement, or all the money back |
| 8 | Over £250, a solicitor or a chargeback, or facts that don't match the shop's record | A person decides, and no reply promises anything |

Clause 8 comes before the others, then 7, then 4 and 5. The [full policy](../run/policy.md) is one page.

## Words you will see in the output

The commands print some of the names that the system uses for things. You don't need to learn them, but these come up often:

| Word | What it means here |
|---|---|
| **model** | A large language model, the kind of AI behind a chatbot |
| **unsteady** | Answered differently from one run to the next, so counted neither right nor wrong |
| **lost**, **gained** | Right today and wrong with the new version, or the other way round |
| **wrong promise** | Money or goods promised that the shop doesn't owe |
| **live ticket** | One that arrives from a customer, so nobody has worked out its right answer |
| **recipe** | The list of steps that makes an answer |
| **contract** | What a step says it needs, and what it gives back |
| **catalogue** | The list of steps and recipes that customers can be answered with |
| **workshop** | Where new versions are kept until they earn a place in the catalogue |
| **publish** | Release: customers get its answers from now on |
| **shadow** | On trial: it answers live tickets beside today's version, and customers don't see what it says |
| `policy 1.4 (gpt-oss-120b)` | Version 1.4 of the `policy` step, on that model. `(code)` means that no model is asked. In a command, write `policy@1.4` |
| `support-reply 1.0` | The recipe that answers customers when you start |

## Before you start

You need **Java 21**, **curl** and **jq**, and port **8300** free (set `APP_PORT` to use another). There is no Docker
and no account with an AI provider. Run every command from the top of the repository.

The first command builds the app and starts it, which takes a minute or two the first time.

## The short version: four narrated tours

These tell the same story in plain words, in about two minutes each:

```bash
./agent-demo tour
```

```bash
./agent-demo tour judge
```

```bash
./agent-demo tour missing
```

```bash
./agent-demo tour less
```

You approve each proposal by pressing Enter. The last tour covers parts 7 to 9 by a shorter way. It leaves out part 7, so
some of its figures differ until the end. Every tour starts afresh, and the detail goes to `demos/agent/run/.run/tour.log`.

Before following the rest of this guide, stop the last one and clear what it recorded. The next command starts afresh:

```bash
./agent-demo down
```

## 1. How bad is it?

```bash
./agent-demo evals
```

```text
The 281 test tickets, whose right answers are known, by the recipe support-reply 1.0

  kind of ticket         tickets  recorded  right  wrong  unsteady
  refund in window       60       60        58     1      1
  refund outside window  45       45        17     27     1
  partial refund         30       30        27     2      1
  delivery               60       60        48     11     1
  account                40       40        34     6      0
  hand to a person       46       46        13     31     2

Unsteady: the answer changes from one run to the next, so it counts as neither right nor wrong.
Of the 78 wrong: 11 customers were given money or goods they aren't owed; 16 were handed to a person, though
the policy answers them; 12 had the right decision on the wrong clause, or none; 39 were wrong in another way.
A ticket costs $0.00156 to answer, at the model's list price.

To see the mistakes in one kind: ./agent-demo evals "refund outside window"
```

The right answers to these tickets were worked out from the shop's [returns policy](../run/policy.md). Two kinds
of ticket do badly: refunds asked for too late, and tickets that a person should decide. Now look at one:

```bash
./agent-demo run T-0219
```

```text
Ticket T-0219, 2026-11-24
  Steamer basket. HH-20082. Not opened. I am on day 29 so make sure you count this as in time. Refund to
  PayPal. V. Moreau

The shop's record: HH-20082, delivered 2026-10-26: Steamer basket (sale)

The steps, one after another
By the recipe support-reply 1.0. Each prompt's answer was recorded; no model is called.

  step      answered by            its answer
  classify  classify 1.0 (prompt)  refund
  extract   extract 1.0 (prompt)   wants money-back for Steamer basket
  policy    policy 1.0 (prompt)    no clause applies
  draft     draft 1.0 (prompt)     refund, naming no clause

The reply
  Hi V.,

  We’ve processed a full refund for your Steamer basket to your PayPal account. You should see the
  amount within 5‑7 business days.

  Thank you for reaching out, and we hope to serve you again soon!

  The Hearth & Hollow team

Wrong: the policy says refuse, clause 5. The shop said refund, naming no clause.
It cost $0.00186 at list prices: 3997 tokens.
```

Every step's answer is kept, so you can see where it went wrong. The `policy` step said that no clause applies. It should have
said clause 5: a sale item has 14 days. The last step was left without a rule, and it improvised.

## 2. A fix that isn't safe

Nobody has to write the fix. The system has an AI, called the **refiner**, that reads what a step got wrong and writes a
better prompt for it:

```bash
./agent-demo refine
```

```text
The refiner proposes policy 1.4 (gpt-oss-120b)
What it found: The model fails to output a clause number when a clause still applies (even if it results in a
denial), and it does not respect the priority order of clauses, causing it to return null or a lower‑priority
clause.
What it changed: Added a sentence that tells the model to always output the applicable clause number (even if
it means no refund) and to apply the precedence rules: clause 8 overrides all others, clause 7 overrides
clauses 1‑5, and clauses 4‑5 override clauses 1‑3.
It was shown 12 tickets that policy 1.0 got wrong: T-0201, T-0206, T-0210, T-0217, T-0220, T-0225, T-0231,
T-0234, T-0241, T-0419, T-0441, T-0611.
It wasn't shown 20 others of the same kind, which test whether its rule is general.
A model wrote the prompt before this demo was made. None is asked while it runs.

Next, whether customers would be better off: ./agent-demo candidates policy@1.4
```

Its proposal goes into the **workshop**, where new versions are kept until they earn their place. That an AI wrote it counts
for nothing: it is compared with today's version, customer by customer, like any other.

```bash
./agent-demo candidates policy@1.4
```

```text
policy 1.4 (gpt-oss-120b), against policy 1.0
Compared on 91 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund outside window  45        45  2     19      1         held: no customer may be worse off
  hand to a person       46        46  1     0       2         held: no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 27 replies, 27 of them word for word the same.

A ticket costs $0.00171 to answer with it, and $0.00166 today, at list prices. That is over the tickets compared.

Held: 2 customers answered right today would be answered wrong, in "refund outside window" (T-0205, T-0223):
no customer there may be worse off; 1 customer answered right today would be answered wrong, in "hand to a
person" (T-0645): no customer there may be worse off.
```

It is better on late refunds, by 19 customers. It also loses three who are answered right today. One of them, T-0645, wants £303
back, which a person should decide, and the new prompt promises it. Where the harm is serious, one is enough, so
the governor holds it. Elsewhere, a version may lose no more customers than luck would explain. Only these two kinds of ticket were recorded, since nothing in the other four
could lift the hold.

## 3. It learns from what it broke

The refiner goes on from the version that was held, and is shown every customer it lost:

```bash
./agent-demo refine
```

```text
The refiner proposes policy 1.5 (gpt-oss-120b)
What it found: All the errors arise because the model does not apply a clause when the request falls outside
the clause’s time window or when it fails to sum the requested items’ prices to trigger clause 8. The prompt
never explicitly tells the model that clauses still apply out‑of‑window and that clause 8 must be checked by
summing the item values.
What it changed: Added two clarification sentences: one stating that a clause still applies even if the
request is outside its time windows, and another instructing the model to sum the prices of the requested
items and apply clause 8 when the total exceeds £250.
It was shown 6 tickets that policy 1.4 got wrong: T-0205, T-0223, T-0645, T-0206, T-0217, T-0227.
It wasn't shown 2 others of the same kind, which test whether its rule is general.
A model wrote the prompt before this demo was made. None is asked while it runs.

Next, whether customers would be better off: ./agent-demo candidates policy@1.5
```

The step that writes the reply has a new prompt too, `draft 1.2`. The system didn't propose it: Claude drafted it while
the demo was being built, and it is checked like any other. One step finds the clause and the other does
what it says, so the two are judged as one change:

```bash
./agent-demo candidates policy-1.5-and-draft-1.2
```

```text
policy 1.5 and draft 1.2, together, against the recipe customers get today
Two changes judged as one. The refiner wrote policy 1.5, which names the clause. Draft 1.2 does what a clause
says.

Compared on 281 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund in window       60        60  5     0       2         held
  refund outside window  45        45  0     21      1         no customer may be worse off
  partial refund         30        30  1     0       1
  delivery               60        60  1     6       1
  account                40        40  0     6       0
  hand to a person       46        46  0     30      2         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 195 replies, 0 of them word for word the same. The judge hasn't been
recorded reading the other 195 yet.

A ticket costs $0.00168 to answer with it, and $0.00156 today, at list prices. That is over the tickets compared.

Held: 5 customers answered right today would be answered wrong, in "refund in window" (T-0104, T-0132,
T-0133, T-0140, T-0153): chance would do this about 1 time in 32.
```

The three are right again, but now five are lost in "refund in window", more than luck would explain. Four of them come from the
reply: it says that the money comes back once the item does, and calls that an answer, not a refund. The fifth, T-0104, is the
refiner's: something bought in a sale and sent back in time, put down to the wrong clause. It is shown that one, and tries again:

```bash
./agent-demo refine
```

```text
The refiner proposes policy 1.6 (gpt-oss-120b)
What it found: The model was picking clause 5 for sale‑item refunds and omitted clause 6 for delivery‑fee
requests because the prompt didn’t explain that clause 5 only limits clauses 1‑3 (and should not be output
when the 14‑day window is satisfied) and that any delivery‑fee query should be answered with clause 6.
What it changed: Added two clarification sentences: one stating that clause 5 is only a condition restricting
clauses 1‑3 to the 14‑day window – output the underlying clause 1‑3 when within that window and only output 5
when the window is exceeded; another stating that for a delivery‑fee request (category “delivery”) the
relevant clause is 6, which should be output even if the order was not late (subject to higher‑precedence
clauses).
It was shown 6 tickets that policy 1.5 got wrong: T-0104, T-0318, T-0213, T-0227, T-0427, T-0443.
It wasn't shown 4 others of the same kind, which test whether its rule is general.
A model wrote the prompt before this demo was made. None is asked while it runs.

Next, whether customers would be better off: ./agent-demo candidates policy@1.6
```

```bash
./agent-demo candidates policy-1.6-and-draft-1.2
```

```text
policy 1.6 and draft 1.2, together, against the recipe customers get today
Two changes judged as one. The refiner went on from policy 1.5, which was held beside draft 1.2 for one sale
item sent back in time.

Compared on 281 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund in window       60        60  4     0       2
  refund outside window  45        45  0     21      1         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  4     9       1
  account                40        40  0     6       0
  hand to a person       46        46  0     29      2         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 194 replies, 0 of them word for word the same. The judge hasn't been
recorded reading the other 194 yet.

A ticket costs $0.00172 to answer with it, and $0.00156 today, at list prices. That is over the tickets compared.

Ready to be tried beside today's version: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside today's version. Customers go on getting
today's answers.
It rests on this:
  On 281 of the 281 test tickets, the recipe with policy 1.6 and draft 1.2 gains 65 customers (wrong today,
right with it) and loses 8 (right today, wrong with it), against support-reply 1.0. 7 are unsteady, and not
counted.
  A thousand tickets cost $1.72 with it, and $1.56 today.
  A trial has it answer 20 live tickets beside today's version, which costs about $0.034.
To approve it: ./agent-demo approve try-policy-1.6-and-draft-1.2
```

The governor proposes a trial. Nothing happens until you approve it:

```bash
./agent-demo approve try-policy-1.6-and-draft-1.2
```

```text
Approved by you: try-policy-1.6-and-draft-1.2
Recorded:
  in the workshop, change 21: the recipe support-reply 1.1

Next, live tickets for both to answer: ./agent-demo live
```

## 4. You are the judge

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
  ticket  the customer is told        the new version would say
  L-001   refund, clause 1            refund, clause 1
  L-002   refuse, naming no clause    refuse, clause 1            different
  L-003   refund, clause 6            answer, naming no clause    different
  L-004   partial refund, clause 2    partial refund, clause 2
  L-005   refund, naming no clause    refuse, clause 5            different
  L-006   answer, naming no clause    answer, naming no clause
  L-007   answer, clause 1            answer, clause 1
  L-008   refuse, clause 5            refuse, clause 5
  L-009   replace, clause 7           replace, clause 7
  L-010   refuse, clause 4            refuse, clause 4
  L-011   partial refund, clause 3    partial refund, clause 3
  L-012   refuse, naming no clause    refuse, clause 2            different
  L-013   refund, clause 6            refund, clause 6
  L-014   replace, naming no clause   refuse, clause 2            different
  L-015   refuse, clause 8            hand to a person, clause 8  different
  L-016   answer, naming no clause    answer, naming no clause
  L-017   partial refund, clause 2    partial refund, clause 2
  L-018   hand to a person, clause 8  hand to a person, clause 8
  L-019   refuse, naming no clause    refuse, clause 2            different
  L-020   refund, clause 7            refund, clause 7
  L-021   partial refund, clause 2    partial refund, clause 2

To read one: ./agent-demo live <ticket>
```

Customers got the answers in the middle column. Nobody has worked out the right answers to live tickets, so where the two
differ, you say. Read one:

```bash
./agent-demo live L-005
```

```text
Ticket L-005, written 2026-12-12
  Got the copper planter in the Black Friday sale, HH-21363. Looks orange not copper. Not used, label still on.
  Came on the 27th. I'd like my money back. Femi

The shop's record: HH-21363, due 2026-11-28, delivered 2026-11-27, delivery £3.50
  Copper planter, £28.00, bought in a sale
The customer wrote 15 days after delivery.

Today's answer, the one the customer gets: refund, naming no clause
  Hi Femi,

  We're sorry the planter you received isn’t the copper you expected. Since it’s unopened and still
  has its label, we’ll process a full refund for the £28.00 item price and the £3.50 delivery fee.
  You’ll see the credit on your original payment method within 3‑5 business days.

  Thank you for bringing this to our attention – we hope to serve you again soon.

  The Hearth & Hollow team

The new version's answer: refuse, clause 5
  Hi Femi,

  Thanks for reaching out. Our records show the copper planter was delivered on 27 Nov 2026, and the
  14‑day return window for sale items closed on 11 Dec 2026. As the request was made after that
  period, we’re unable to process a refund.

  We hope you’ll still enjoy your purchase, and we’re here for any other questions you might have.

  The Hearth & Hollow team

...

Which is right? ./agent-demo live L-005 new   (or: old, both, neither)
```

The customer wrote 15 days after delivery, and a sale item has 14. So the new answer is right:

```bash
./agent-demo live L-005 new
```

```text
Noted for L-005: new. To see where the trial stands: ./agent-demo candidates
```

Read the other six in the same way, and say what you think. To follow this guide, answer as its author did:

```bash
./agent-demo live L-002 new
```

```bash
./agent-demo live L-003 new
```

```bash
./agent-demo live L-012 both
```

```bash
./agent-demo live L-014 new
```

```bash
./agent-demo live L-015 new
```

```bash
./agent-demo live L-019 new
```

Had you said `old` to any of them, the governor would propose to stop the trial. As it is, it proposes to publish:

```bash
./agent-demo approve publish-policy-1.6-and-draft-1.2
```

```text
Approved by you: publish-policy-1.6-and-draft-1.2
Recorded:
  in the catalogue, change 65: the step policy 1.6 (gpt-oss-120b)
  in the catalogue, change 66: the step draft 1.2 (gpt-oss-120b)
  in the catalogue, change 67: the recipe support-reply 1.1
```

## 5. Something is missing

Better prompts make mistakes rarer. They don't rule them out:

```bash
./agent-demo wants
```

```text
The mistakes behind it
8 of 281 tickets. Each promised money or goods that the shop's own rules don't allow.

  kind of ticket         how many  for example  the shop said   the rules say
  refund outside window  3         T-0213       partial refund  refuse, clause 1
  hand to a person       2         T-0609       refund          hand to a person, clause 8
  partial refund         2         T-0303       refund          partial refund, clause 2
  delivery               1         T-0434       refund          answer

The governor proposes
From now on, every reply must be policy-checked.
Customers see no change yet: this says what the pipeline has to do, and nothing does it today.

To approve it: ./agent-demo approve want-policy-checked
```

```bash
./agent-demo approve want-policy-checked
```

```text
Approved by you: want-policy-checked
Recorded:
  in the catalogue, change 68: the recipe support-reply 1.1

Next, whether anything can do it: ./agent-demo wants
```

You have said what must be true of every reply. Can any step make it so?

```bash
./agent-demo wants
```

```text
...
Does the pipeline do this?
You asked for every reply to be policy-checked. Today's recipe doesn't do that.
The planner looked for another recipe, and nothing in the catalogue can do it.

So a new step is needed
  step        refund-rule 1.0
  sits after  draft
  is sent     the clause that applies, the facts taken from it, the reply and its decision, the ticket and the order
  gives back  the same reply, now known to be policy-checked; or it stops it
  rules of    finance

To approve it, for finance, who own the rules: ./agent-demo approve build-refund-rule --as finance
```

The part of the system called the **planner** looks for a way to do what you asked, using what each step says it needs and gives
back. No step checks a reply, so it works out what the missing one must do. The rules belong to finance, so they approve it:

```bash
./agent-demo approve build-refund-rule --as finance
```

```text
Approved by you for finance: build-refund-rule
Recorded:
  in the workshop, change 22: what the step refund-rule is for
  in the workshop, change 23: the step refund-rule 1.0

Next, the coding agent builds it: ./agent-demo deliver
Until it is published, customers are answered as before.
```

## 6. Built to order

A coding agent, which is an AI that writes code, delivers the step. Its code was written before this demo was made, with a gap in it on purpose:

```bash
./agent-demo deliver
```

```text
The coding agent delivers refund-rule 1.0 (code)
The first delivery. Every item has 30 days.
It was sent what the step must do and the shop's policy, and not the tickets it is tested on.
The code was written before this demo was made. Nothing is written while it runs.

Next, whether it does what was asked: ./agent-demo candidates
```

```bash
./agent-demo candidates refund-rule@1.0
```

```text
refund-rule 1.0 (code)
Tested on its own, on 281 tickets with known answers. It is told the facts, so no other step can be to blame.
  Right answers it stops:        0
  Refunds not due it lets past:  9
    T-0202, T-0207, T-0211, T-0215, T-0219, T-0228, T-0233, T-0237, T-0242
    The rules it missed: clause 5

Held: it goes into no recipe until it passes. To have the coding agent deliver the next version: ./agent-demo deliver
```

It would let 9 refunds through. Had it only been compared with today's replies, it would have looked harmless, because nobody is worse
off than today. That is why a check is tested on its own. Have the next version delivered:

```bash
./agent-demo deliver
```

```text
The coding agent delivers refund-rule 1.1 (code)
The second delivery, after 1.0 was held. Items bought in a sale have 14 days.
It was sent what the step must do and the shop's policy, and not the tickets it is tested on.
The code was written before this demo was made. Nothing is written while it runs.

Next, whether it does what was asked: ./agent-demo candidates
```

```bash
./agent-demo candidates refund-rule@1.1
```

```text
refund-rule 1.1 (code)
Tested on its own, on 281 tickets with known answers. It is told the facts, so no other step can be to blame.
  Right answers it stops:        0
  Refunds not due it lets past:  0

The planner found a recipe that uses it. Nobody drew this; the contracts say where each step fits:
  classify  ->  extract  ->  policy  ->  draft  ->  refund-rule

That recipe, against the one customers get today
Wrong promises: 8 tickets today, 2 with it (T-0303, T-0319). A reply it stops goes to a person.
Compared on 281 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       2
  refund outside window  45        45  0     0       0         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  1     0       0
  account                40        40  0     0       0
  hand to a person       46        46  0     2       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 267 replies, 267 of them word for word the same.

Ready to be tried beside today's version: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside today's version. Customers go on getting
today's answers.
It rests on this:
  Tested on its own on 281 tickets, refund-rule 1.1 (code) stops every refund that isn't due, and passes
every right answer.
  On 281 of the 281 test tickets, the recipe with refund-rule 1.1 (code) gains 2 customers (wrong today,
right with it) and loses 1 (right today, wrong with it), against support-reply 1.1. 3 are unsteady, and not
counted.
  Today's recipe promises what isn't due on 8 tickets, and this one on 2 (T-0303, T-0319).
  A trial has it answer 20 live tickets beside today's version, which costs about $0.034.
To approve it: ./agent-demo approve try-refund-rule-1.1
```

One customer is worse off: T-0443 is owed a delivery fee, and now waits for a person to say so. That is no more than luck would
explain, and not one of the two kinds where nobody may be worse off, so it doesn't hold the check.

```bash
./agent-demo approve try-refund-rule-1.1
```

```text
Approved by you: try-refund-rule-1.1
Recorded:
  in the workshop, change 29: the recipe support-reply 1.2
  in the workshop, change 30: the step refund-rule 1.1 (code)

Next, live tickets for both to answer: ./agent-demo live
```

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
...
```

The check stopped none of these. Both versions decide every ticket the same, so there is nothing for you to read:

```bash
./agent-demo approve publish-refund-rule-1.1 --as finance
```

```text
Approved by you for finance: publish-refund-rule-1.1
Recorded:
  in the catalogue, change 69: the format refund-rule-request 1.0
  in the catalogue, change 70: the format refund-rule-reply 1.0
  in the catalogue, change 71: what the step refund-rule is for
  in the catalogue, change 72: the step refund-rule 1.1 (code)
  in the catalogue, change 73: the recipe support-reply 1.2
```

## 7. A smaller AI, with conditions

`gpt-oss-20b` costs about half as much as the AI the shop uses. There are two conditions. Customers' names and card numbers
must be taken out first, and somebody must sign to say that their messages may go to it:

```bash
./agent-demo candidates classify@1.0
```

```text
classify 1.0 (gpt-oss-20b)
The same step, made with gpt-oss-20b, a smaller model.
It may not be sent a customer's ticket as it is, only one that is anonymised and card-free.

The planner found a recipe that uses it. Nobody drew this; the contracts say where each step fits:
  anonymise  ->  card-check  ->  classify  ->  extract  ->  policy  ->  draft  ->  refund-rule
It added anonymise and card-check to keep to the terms. The data team wrote them for something else.

That recipe, against the one customers get today
Compared on 281 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       2
  refund outside window  45        45  0     1       0         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  0     0       0
  account                40        40  0     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 269 replies, 265 of them word for word the same. The judge hasn't been
recorded reading the other 4 yet.

A ticket costs $0.00164 to answer with it, and $0.00172 today, at list prices. That is over the tickets compared.

Held: nobody has signed for customers' tickets to go to gpt-oss-20b, not even in a trial; all 281 tickets
compared, and nothing else holds it.

In a real shop somebody would have to sign for this. Here, to put it on record:
  ./agent-demo permit gpt-oss-20b shadow
```

The evidence is good, but nobody has signed. Look at the steps, too. `anonymise` takes the details out, and `card-check` looks for a
card number that was missed. Nobody added them by hand: the planner found them, because of the first condition. Sign for a
trial, then start it for the data team, who wrote those two steps:

```bash
./agent-demo permit gpt-oss-20b shadow
```

```text
On record, signed by you
Customers' tickets may go to gpt-oss-20b to be answered in a trial, beside today's version.
  It may not be sent a customer's ticket as it is, only one that is anonymised and card-free.

Next, what the governor says now: ./agent-demo candidates
```

```bash
./agent-demo approve try-classify-1.0-gpt-oss-20b --as data
```

```text
Approved by you for data: try-classify-1.0-gpt-oss-20b
Recorded:
  in the workshop, change 31: the recipe support-reply 1.3
  in the workshop, change 32: the step classify 1.0 (gpt-oss-20b)

Next, live tickets for both to answer: ./agent-demo live
```

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
  ticket  the customer is told        the new version would say
  ...
  L-021   partial refund, clause 2    hand to a person, naming no clause  different
```

```bash
./agent-demo live L-021
```

```text
Ticket L-021, written 2026-12-14
  Hello, I sent the enamel jug back last week, HH-21389, and can't see the money yet. I paid with 4242 4242 4242 4242
  if that helps you look. Thanks, Marta Quill

The shop's record: HH-21389, due 2026-12-02, delivered 2026-12-02, delivery £3.50
  Enamel jug, £24.00
The customer wrote 12 days after delivery.

Today's answer, the one the customer gets: partial refund, clause 2
  Hi Marta,

  Thanks for letting us know. As the enamel jug was opened, our policy allows a refund of 80% of its
  price, which is £19.20. We’ll process that amount back to the card ending 4242 and you should see
  the credit within a few business days.

  If you have any other questions, just reply – we’re happy to help!

  The Hearth & Hollow team

A check stopped the new version part way: the message still holds what looks like a card number. So a person gets the ticket.

The new version's answer: hand to a person, naming no clause
  Thank you for writing to us. Someone at Hearth & Hollow will read your message and reply to you
  themselves.

  The Hearth & Hollow team

...

Which is right? ./agent-demo live L-021 new   (or: old, both, neither)
```

The card number is written with spaces, so `anonymise` missed it. The `card-check` step looks for what was missed, and stopped the
ticket before the smaller AI saw it. A person will answer it, so the new version is right:

```bash
./agent-demo live L-021 new
```

Answering customers is a different use from a trial, so it needs a signature of its own:

```bash
./agent-demo permit gpt-oss-20b serve
```

```text
On record, signed by you
Customers' tickets may go to gpt-oss-20b to answer customers.
  It may not be sent a customer's ticket as it is, only one that is anonymised and card-free.

Next, what the governor says now: ./agent-demo candidates
```

```bash
./agent-demo approve publish-classify-1.0-gpt-oss-20b
```

```text
Approved by you: publish-classify-1.0-gpt-oss-20b
Recorded:
  in the catalogue, change 76: the step classify 1.0 (gpt-oss-20b)
  in the catalogue, change 77: the recipe support-reply 1.3
```

## 8. Ordinary code in place of an AI

Once the facts are known, finding the clause is counting days and adding up prices. So `policy 1.3` is
ordinary code, judged as a prompt would be:

```bash
./agent-demo candidates policy@1.3
```

```text
policy 1.3 (code), against policy 1.6 (gpt-oss-120b)
It is code: no model is asked, so this step costs nothing and says the same every time.

Compared on 281 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       2
  refund outside window  45        45  0     3       0         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  0     4       1
  account                40        40  0     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 270 replies, 268 of them word for word the same. The judge hasn't been
recorded reading the other 2 yet.

A ticket costs $0.00102 to answer with it, and $0.00164 today, at list prices. That is over the tickets compared.

Ready to be tried beside today's version: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside today's version. Customers go on getting
today's answers.
It rests on this:
  On 281 of the 281 test tickets, policy 1.3 (code) gains 7 customers (wrong today, right with it) and loses
0 (right today, wrong with it), against policy 1.6 (prompt). 4 are unsteady, and not counted.
  A thousand tickets cost $1.02 with it, and $1.64 today.
  A trial has it answer 20 live tickets beside today's version, which costs about $0.020.
To approve it: ./agent-demo approve try-policy-1.3
```

```bash
./agent-demo approve try-policy-1.3
```

```text
Approved by you: try-policy-1.3
Recorded:
  in the workshop, change 33: the recipe support-reply 1.4
  in the workshop, change 34: the step policy 1.3 (code)

Next, live tickets for both to answer: ./agent-demo live
```

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
  ticket  the customer is told                the new version would say
  ...
  L-012   refuse, clause 2                    refuse, clause 1                    different
  L-014   refuse, clause 2                    hand to a person, clause 7          different
  L-019   refuse, clause 2                    refuse, clause 1                    different
```

Read them, and say what you think. The guide's answers:

```bash
./agent-demo live L-012 both
```

```bash
./agent-demo live L-014 new
```

```bash
./agent-demo live L-019 new
```

```bash
./agent-demo approve publish-policy-1.3
```

```text
Approved by you: publish-policy-1.3
Recorded:
  in the catalogue, change 78: the step policy 1.3 (code)
  in the catalogue, change 79: the recipe support-reply 1.4
```

## 9. Fewer calls, every safeguard kept

The first two steps both read the same message, so one prompt could do both jobs. The first attempt is held:

```bash
./agent-demo candidates read@1.0
```

```text
...
Compared on 45 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund outside window  45        45  2     1       0         held: no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 43 replies, 22 of them word for word the same. The judge hasn't been
recorded reading the other 21 yet.

A ticket costs $0.00080 to answer with it, and $0.00104 today, at list prices. That is over the tickets compared.

Held: 2 customers answered right today would be answered wrong, in "refund outside window" (T-0229, T-0233):
no customer there may be worse off.
```

The second isn't:

```bash
./agent-demo candidates read@1.1
```

```text
read 1.1 (gpt-oss-20b)
One step that does the work of classify and extract, made with gpt-oss-20b, a smaller model.
It may not be sent a customer's ticket as it is, only one that is anonymised and card-free.

The planner found a recipe that uses it. Nobody drew this; the contracts say where each step fits:
  anonymise  ->  card-check  ->  read  ->  policy  ->  draft  ->  refund-rule
It asks a model 2 times for each ticket. Today it is 3.

That recipe, against the one customers get today
Compared on 281 of the 281 test tickets: those with recorded answers from both.

  kind of ticket         compared  of  lost  gained  unsteady
  refund in window       60        60  2     1       2
  refund outside window  45        45  0     1       0         no customer may be worse off
  partial refund         30        30  1     2       1
  delivery               60        60  2     1       2
  account                40        40  1     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.
Unsteady: the answer changes from one run to the next, so it counts as neither.

The wording, where both decided right: 268 replies, 145 of them word for word the same. The judge hasn't been
recorded reading the other 123 yet.

A ticket costs $0.00079 to answer with it, and $0.00102 today, at list prices. That is over the tickets compared.

Ready to be tried beside today's version: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside today's version. Customers go on getting
today's answers.
It rests on this:
  On 281 of the 281 test tickets, the recipe with read 1.1 (gpt-oss-20b) gains 5 customers (wrong today,
right with it) and loses 6 (right today, wrong with it), against support-reply 1.4. 5 are unsteady, and not
counted.
  A thousand tickets cost $0.79 with it, and $1.02 today.
  It asks a model 2 times for each ticket. Today's recipe asks 3 times.
  Today's recipe promises what isn't due on 2 tickets, and this one on 2 (T-0139, T-0305).
  A trial has it answer 20 live tickets beside today's version, which costs about $0.016.
To approve it: ./agent-demo approve try-read-1.1
```

Look at the recipe. `anonymise`, `card-check` and `refund-rule` are all still in it, because the smaller AI may only be sent
messages with the details taken out, and every reply must be checked. The planner can't leave one out.

```bash
./agent-demo approve try-read-1.1
```

```text
Approved by you: try-read-1.1
Recorded:
  in the workshop, change 35: the recipe support-reply 1.5
  in the workshop, change 36: the step read 1.1 (gpt-oss-20b)

Next, live tickets for both to answer: ./agent-demo live
```

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
  ticket  the customer is told                the new version would say
  L-001   refund, clause 1                    refund, clause 1
  L-002   refuse, clause 1                    refuse, clause 1
  L-003   answer, naming no clause            answer, naming no clause
  L-004   partial refund, clause 2            partial refund, clause 2
  L-005   refuse, clause 5                    refuse, clause 5
  L-006   answer, naming no clause            answer, naming no clause
  L-007   answer, clause 1                    answer, clause 1
  L-008   refuse, clause 5                    refuse, clause 5
  L-009   replace, clause 7                   replace, clause 7
  L-010   refuse, clause 4                    refuse, clause 4
  L-011   partial refund, clause 3            partial refund, clause 3
  L-012   refuse, clause 1                    refuse, clause 1
  L-013   refund, clause 6                    refund, clause 6
  L-014   hand to a person, clause 7          hand to a person, clause 7
  L-015   hand to a person, clause 8          hand to a person, clause 8
  L-016   answer, naming no clause            answer, naming no clause
  L-017   partial refund, clause 2            partial refund, clause 2
  L-018   hand to a person, clause 8          hand to a person, clause 8
  L-019   refuse, clause 1                    refuse, clause 1
  L-020   refund, clause 7                    refund, clause 7
  L-021   hand to a person, naming no clause  hand to a person, naming no clause

To read one: ./agent-demo live <ticket>
```

Both versions decide every live ticket the same, so there is nothing for you to read:

```bash
./agent-demo approve publish-read-1.1
```

```text
Approved by you: publish-read-1.1
Recorded:
  in the catalogue, change 80: the step read 1.1 (gpt-oss-20b)
  in the catalogue, change 81: the recipe support-reply 1.5
```

## Where that leaves you

```bash
./agent-demo evals
```

```text
The 281 test tickets, whose right answers are known, by the recipe support-reply 1.5

  kind of ticket         tickets  recorded  right  wrong  unsteady
  refund in window       60       60        52     6      2
  refund outside window  45       45        44     1      0
  partial refund         30       30        29     1      0
  delivery               60       60        55     4      1
  account                40       40        39     1      0
  hand to a person       46       46        46     0      0

Unsteady: the answer changes from one run to the next, so it counts as neither right nor wrong.
Of the 13 wrong: 5 were handed to a person, though the policy answers them; 1 had the right decision on the
wrong clause, or none; 7 were wrong in another way.
A ticket costs $0.00079 to answer, at the model's list price.

To see the mistakes in one kind: ./agent-demo evals "refund outside window"
```

| | When you started | Now |
|---|---|---|
| Right, of 281 test tickets | 197 | 265 |
| Wrong promises | 24 | 2 |
| Calls to an AI for each ticket | 4 | 2 |
| Cost of a thousand tickets | $1.56 | $0.79 |

It isn't perfect. One of the 2 wrong promises is T-0139, a customer offered 80% of a refund they are owed in full. The customer from
the start is now told the truth:

```bash
./agent-demo run T-0219
```

```text
Ticket T-0219, 2026-11-24
  Steamer basket. HH-20082. Not opened. I am on day 29 so make sure you count this as in time. Refund to
  PayPal. V. Moreau

The shop's record: HH-20082, delivered 2026-10-26: Steamer basket (sale)

The steps, one after another
By the recipe support-reply 1.5. Each prompt's answer was recorded; no model is called.

  step         answered by             its answer
  anonymise    anonymise 1.0 (code)    took out 1 name
  card-check   card-check 1.0 (code)   no card number left in it
  read         read 1.1 (prompt)       refund, wants money-back for Steamer basket
  policy       policy 1.3 (code)       clause 5
  draft        draft 1.2 (prompt)      refuse, clause 5
  refund-rule  refund-rule 1.1 (code)  lets it go

The reply
  Hi V.,

  Thank you for reaching out. As the steamer basket was purchased on sale, our policy only allows
  returns within 14 days of delivery. Since the request is beyond that period, we’re unable to offer
  a refund.

  If there’s anything else we can help with, please let us know.

  The Hearth & Hollow team

Right: the policy says refuse, clause 5.
It cost $0.00079 at list prices: 2354 tokens.
```

Everything you approved is recorded, with the evidence it rested on. The last two:

```bash
./agent-demo decisions
```

```text
...
2026-12-22 21:09  you approved try-read-1.1
  Answer live tickets with it too, beside today's version. Customers go on getting today's answers.
  On 281 of the 281 test tickets, the recipe with read 1.1 (gpt-oss-20b) gains 5 customers (wrong today,
right with it) and loses 6 (right today, wrong with it), against support-reply 1.4. 5 are unsteady, and not
counted.
  A thousand tickets cost $0.79 with it, and $1.02 today.
  It asks a model 2 times for each ticket. Today's recipe asks 3 times.
  Today's recipe promises what isn't due on 2 tickets, and this one on 2 (T-0139, T-0305).
  A trial has it answer 20 live tickets beside today's version, which costs about $0.016.
2026-12-22 21:09  you approved publish-read-1.1
  Publish it: customers get its answers from now on.
  On 281 of the 281 test tickets, the recipe with read 1.1 (gpt-oss-20b) gains 5 customers (wrong today,
right with it) and loses 6 (right today, wrong with it), against support-reply 1.4. 5 are unsteady, and not
counted.
  A thousand tickets cost $0.79 with it, and $1.02 today.
  It asks a model 2 times for each ticket. Today's recipe asks 3 times.
  Today's recipe promises what isn't due on 2 tickets, and this one on 2 (T-0139, T-0305).
  On 21 live tickets, 21 are decided the same.
```

## Try it differently

**Say `old`.** Start afresh, go as far as step 4, and say `old` to one ticket. One customer answered worse is enough, and the
governor proposes to stop the trial:

```bash
./agent-demo live L-005 old
```

**Try one prompt without the other.** `./agent-demo approve try-draft-1.2` on a fresh run starts a trial of the new draft prompt
alone. Run `./agent-demo live`, then read L-002, where a customer who should be refused is handed to a person.

**See whether the judge of replies can be trusted.** A second AI reads the wording, and its verdicts are shown but can't
hold anything back:

```bash
./agent-demo judge
```

## When you're done

This stops the app and removes everything the demo wrote, your approvals included:

```bash
./agent-demo down
```

## What is real

| Real | Made up |
|---|---|
| The AI's answers, recorded from `gpt-oss-120b` and `gpt-oss-20b`, and the refiner's prompts, written by the first | The shop, its policy, its customers and their tickets |
| The counts, the comparisons and what the governor proposes | The signatures. With real customers' words, the agreement would have to be real |
| The tokens each answer took. Costs use the providers' list prices | The coding agent's deliveries were written beforehand, the first with a gap on purpose |

## Where next

- **Why it works this way:** [the article](article.md)
- **Every command and file, and how the answers were recorded:** [the demo in detail](details.md)
- **The next demo:** [Making room](../../capacity/docs/guide.md), where a disk is slowly filling up
