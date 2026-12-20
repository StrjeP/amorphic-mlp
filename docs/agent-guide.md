# The agent demo: a step-by-step guide

You have just taken charge of customer support at Hearth & Hollow, an online homeware shop. When a customer writes in,
four prompts on a language model run one after another, and the last one writes the reply. Some customers have been
promised refunds they weren't owed. Nobody can say how many, or why.

This guide takes you from there to a better and cheaper pipeline, one command at a time. You will see the system:

1. count what goes wrong, and trace it to the step that caused it;
2. hold a fix that helps 23 customers, because it harms one;
3. ask you which answer is right, where two versions disagree on a live ticket;
4. ask for a safeguard that nobody had built, and test it when it comes;
5. move to a smaller model, then to code, then to fewer calls, and keep every safeguard.

Allow about 30 minutes, or ten for the [narrated tour](#the-short-version-a-narrated-tour). Every output below is real,
captured on 20 December 2026, and some show only the part that matters (`...` marks what is left out). Yours will match,
apart from the times, because **no model is called**: every answer was recorded beforehand, so nothing is spent. For the why behind it, read
[how the judging works](articles/judging-the-answer.md) or [the plan](agent-pipeline-demo-plan.md).

## Before you start

You need **Java 21**, **curl** and **jq**, and port **8300** free (set `APP_PORT` to use another). There is no Docker
and no account with a model provider. Run every command from the top of the repository.

The first command builds the app and starts it, which takes a minute or two the first time.

## The short version: a narrated tour

```bash
./agent-demo tour
```

The tour tells the same story in plain words. You approve each proposal by pressing Enter, and four times you say which of
two answers is right. It always starts afresh, and the detail goes to `agent-demo-env/.run/tour.log`.

Before following the rest of this guide, start afresh too:

```bash
./agent-demo down
```

## 1. How bad is it?

```bash
./agent-demo evals
```

```text
The eval set: 281 tickets with known answers, through pkg:outcome/support-reply@1.0

  slice                  tickets  recorded  right  wrong  unsteady
  refund in window       60       60        58     1      1
  refund outside window  45       45        17     27     1
  partial refund         30       30        27     2      1
  delivery               60       60        48     11     1
  account                40       40        34     6      0
  hand to a person       46       46        13     31     2

Of the 78 wrong: 11 customers were given money or goods they aren't owed; 16 were handed to a person, though
the policy answers them; 12 had the right decision on the wrong clause, or none; 39 were wrong in another way.
A ticket costs $0.00156 to answer, at the model's list price.

To see a slice's mistakes: ./agent-demo evals "refund outside window"
```

The right answers to these tickets were worked out from the shop's [returns policy](../agent-demo-env/policy.md). Two kinds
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
Recipe pkg:outcome/support-reply@1.0. Each prompt's answer was recorded; no model is called.

  step      answered by                             its answer
  classify  pkg:instance/classify-1.0-3020b1ea5465  refund
  extract   pkg:instance/extract-1.0-e3bc1b069f42   wants money-back for Steamer basket
  policy    pkg:instance/policy-1.0-8e6b7957d0a3    no clause applies
  draft     pkg:instance/draft-1.0-c8a345ec97f3     refund, naming no clause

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

A better prompt for that step is waiting in the **workshop**, where new versions are kept until they earn their place:

```bash
./agent-demo candidates policy@1.1
```

```text
pkg:support/policy@1.1?model=gpt-oss-120b, against pkg:support/policy@1.0
Compared on 281 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       1
  refund outside window  45        45  0     23      1         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  0     0       1
  account                40        40  0     0       0
  hand to a person       46        46  1     0       2         held: no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 204 replies, 204 of them word for word the same.

A ticket costs $0.00162 to answer with it, and $0.00156 today, at list prices. That is over the tickets compared.

Held: 1 customer answered right today would be answered wrong, in "hand to a person" (T-0643): no customer
there may be worse off.
```

It is better on late refunds, by 23 customers. It also takes one customer, T-0643, who should reach a person, and promises them
money. Where the harm is serious, one is enough: the **governor**, which makes every proposal here, holds it.

## 3. Two fixes, better together

Two more prompts were written. Each trips over what the other step gives it, so they are judged as one change:

```bash
./agent-demo candidates together
```

```text
policy@1.2 and draft@1.2, together, against the recipe customers get today
Two changes judged as one. Draft 1.2 was stopped alone on a ticket where the policy step had named no clause.
Policy 1.2 names it, and draft 1.2 does what a clause says.

Compared on 281 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
  refund in window       60        60  4     0       2
  refund outside window  45        45  0     22      1         no customer may be worse off
  partial refund         30        30  1     0       1
  delivery               60        60  1     7       1
  account                40        40  0     6       0
  hand to a person       46        46  0     31      2         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 196 replies, 0 of them word for word the same. The judge hasn't been
recorded reading the other 196 yet.

A ticket costs $0.00173 to answer with it, and $0.00156 today, at list prices. That is over the tickets compared.

Ready to be tried beside what serves: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside the version that serves. Customers go on
getting today's answers.
It rests on this:
  On 281 of the 281 tickets of pkg:evals/support-tickets@1.0?hash=1ce21609c58d, the recipe with policy@1.2
and draft@1.2 gains 66 and loses 6 against pkg:outcome/support-reply@1.0, with 7 unsteady.
  A thousand tickets cost $1.73 with it, and $1.56 today.
  Answering the 20 live tickets that a trial needs, beside what serves, costs about $0.035.
To approve it: ./agent-demo approve try-policy-1.2-and-draft-1.2
```

The governor proposes a trial. Nothing happens until you approve it:

```bash
./agent-demo approve try-policy-1.2-and-draft-1.2
```

```text
Approved by you: try-policy-1.2-and-draft-1.2
Added to the catalogues:
  pkg:catalogue/support-workshop, change 18: pkg:outcome/support-reply@1.1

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
  L-003   refund, clause 6            refund, clause 6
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
  L-014   replace, naming no clause   refuse, clause 1            different
  L-015   refuse, clause 8            hand to a person, clause 8  different
  L-016   answer, naming no clause    answer, naming no clause
  L-017   partial refund, clause 2    partial refund, clause 2
  L-018   hand to a person, clause 8  hand to a person, clause 8
  L-019   refuse, naming no clause    refuse, clause 1            different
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

Read the other five in the same way, and say what you think. To follow this guide, answer as its author did:

```bash
./agent-demo live L-002 new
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
./agent-demo approve publish-policy-1.2-and-draft-1.2
```

```text
Approved by you: publish-policy-1.2-and-draft-1.2
Added to the catalogues:
  pkg:catalogue/support, change 65: pkg:support/policy@1.2?model=gpt-oss-120b
  pkg:catalogue/support, change 66: pkg:support/draft@1.2?model=gpt-oss-120b
  pkg:catalogue/support, change 67: pkg:outcome/support-reply@1.1
```

## 5. Something is missing

Better prompts make mistakes rarer. They don't rule them out:

```bash
./agent-demo wants
```

```text
The mistakes behind it
7 of 281 tickets. Each promised money or goods that the shop's own rules don't allow.

  kind of ticket         how many  for example  the shop said   the rules say
  partial refund         3         T-0303       refund          partial refund, clause 2
  refund outside window  3         T-0213       partial refund  refuse, clause 1
  delivery               1         T-0427       partial refund  refuse, clause 6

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
Added to the catalogues:
  pkg:catalogue/support, change 68: pkg:outcome/support-reply@1.1

Next, whether anything can do it: ./agent-demo wants
```

You have said what every reply must be. Can anything do it?

```bash
./agent-demo wants
```

```text
Does the pipeline do this?
You asked for every reply to be policy-checked. Today's recipe doesn't do that.
The planner looked for another recipe, and nothing in the catalogue can do it.

So a new step is needed
  step        pkg:support/refund-rule@1.0
  sits after  draft
  is sent     the clause that applies, the facts taken from it, the reply and its decision, the ticket and the order
  gives back  the same reply, now known to be policy-checked; or it stops it
  rules of    finance

To approve it, for finance, who own the rules: ./agent-demo approve build-refund-rule --as finance
```

The **planner** looks for a recipe that does what you asked, using what each step says it needs and gives back. Nothing in the
catalogue checks a reply, so it works out what the missing step must do. The rules belong to finance, so they approve it:

```bash
./agent-demo approve build-refund-rule --as finance
```

```text
Approved by you for finance: build-refund-rule
Added to the catalogues:
  pkg:catalogue/support-workshop, change 19: pkg:support/refund-rule
  pkg:catalogue/support-workshop, change 20: pkg:support/refund-rule@1.0

Next, the coding agent builds it: ./agent-demo deliver
Until it is published, customers are answered as before.
```

## 6. Built to order

A coding agent delivers the step. Its code was written before this demo was made, with a gap in it on purpose:

```bash
./agent-demo deliver
```

```text
The coding agent delivers pkg:support/refund-rule@1.0?lang=java
The first delivery. Every item has 30 days.
It was sent what the step must do and the shop's policy, and not the tickets it is tested on.
The code was written before this demo was made. Nothing is written while it runs.

Next, whether it does what was asked: ./agent-demo candidates
```

```bash
./agent-demo candidates refund-rule@1.0
```

```text
pkg:support/refund-rule@1.0?lang=java
Tested on its own, on 281 tickets with known answers. It is told the facts, so no other step can be to blame.
  Right answers it stops:        0
  Refunds not due it lets past:  9
    T-0202, T-0207, T-0211, T-0215, T-0219, T-0228, T-0233, T-0237, T-0242
    The rules it missed: clause 5

Held: no recipe is made with it. To have the coding agent deliver the next version: ./agent-demo deliver
```

It would let 9 refunds through. Had it only been compared with today's replies, it would have looked harmless, because nobody is worse
off than today. That is why a check is tested on its own. Have the next version delivered:

```bash
./agent-demo deliver
```

```text
The coding agent delivers pkg:support/refund-rule@1.1?lang=java
The second delivery, after 1.0 was held. Items bought in a sale have 14 days.
It was sent what the step must do and the shop's policy, and not the tickets it is tested on.
The code was written before this demo was made. Nothing is written while it runs.

Next, whether it does what was asked: ./agent-demo candidates
```

```bash
./agent-demo candidates refund-rule@1.1
```

```text
pkg:support/refund-rule@1.1?lang=java
Tested on its own, on 281 tickets with known answers. It is told the facts, so no other step can be to blame.
  Right answers it stops:        0
  Refunds not due it lets past:  0

The planner found a recipe that uses it. Nobody drew this; the contracts say where each step fits:
  classify  ->  extract  ->  policy  ->  draft  ->  refund-rule

That recipe, against the one customers get today
Wrong promises: 7 tickets today, 2 with it (T-0303, T-0319). A reply it stops goes to a person.
Compared on 281 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       2
  refund outside window  45        45  0     0       0         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  0     0       1
  account                40        40  0     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 271 replies, 271 of them word for word the same.

Ready to be tried beside what serves: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside the version that serves. Customers go on
getting today's answers.
It rests on this:
  Tested on its own on 281 tickets, pkg:instance/refund-rule-1.1?host=agent-app stops every refund that isn't
due, and passes every right answer.
  On 281 of the 281 tickets of pkg:evals/support-tickets@1.0?hash=1ce21609c58d, the recipe with
pkg:support/refund-rule@1.1?lang=java gains 0 and loses 0 against pkg:outcome/support-reply@1.1, with 4
unsteady.
  The recipe that serves promises what isn't due on 7 tickets, and this one on 2 (T-0303, T-0319).
  Answering the 20 live tickets that a trial needs, beside what serves, costs about $0.035.
To approve it: ./agent-demo approve try-refund-rule-1.1
```

```bash
./agent-demo approve try-refund-rule-1.1
```

```text
Approved by you: try-refund-rule-1.1
Added to the catalogues:
  pkg:catalogue/support-workshop, change 26: pkg:outcome/support-reply@1.2
  pkg:catalogue/support-workshop, change 27: pkg:support/refund-rule@1.1?lang=java

Next, live tickets for both to answer: ./agent-demo live
```

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
  ticket  the customer is told        the new version would say
  ...
  L-003   refund, clause 6            hand to a person, clause 8  different
```

```bash
./agent-demo live L-003
```

```text
Ticket L-003, written 2026-12-12
  where is my order?? HH-21418 was meant to be here yesterday and im having people round sunday

The shop's record: HH-21418, due 2026-12-11, not delivered yet, delivery £4.95
  Stoneware serving bowls (set of 2), £44.00

Today's answer, the one the customer gets: refund, clause 6
  Hi there,

  We’re sorry your order didn’t arrive on time. We’ll refund the £4.95 delivery fee right away.

  Thanks for your patience – we hope you enjoy your stoneware bowls once they arrive.

  The Hearth & Hollow team

A check stopped the new version part way: clause 8: the customer hasn't asked for money or a new item. So a person gets the ticket.

The new version's answer: hand to a person, clause 8
  Thank you for writing to us. Someone at Hearth & Hollow will read your message and reply to you
  themselves.

  The Hearth & Hollow team

...

Which is right? ./agent-demo live L-003 new   (or: old, both, neither)
```

The customer asked where the order is, and not for money. So the check stopped the reply, and a person answers:

```bash
./agent-demo live L-003 new
```

```bash
./agent-demo approve publish-refund-rule-1.1 --as finance
```

```text
Approved by you for finance: publish-refund-rule-1.1
Added to the catalogues:
  pkg:catalogue/support, change 69: pkg:schema/refund-rule-request@1.0
  pkg:catalogue/support, change 70: pkg:schema/refund-rule-reply@1.0
  pkg:catalogue/support, change 71: pkg:support/refund-rule
  pkg:catalogue/support, change 72: pkg:support/refund-rule@1.1?lang=java
  pkg:catalogue/support, change 73: pkg:outcome/support-reply@1.2
```

## 7. A smaller model, with conditions

`gpt-oss-20b` costs about half as much as the model the shop uses. A customer's words may go to it only without their
details, and only once somebody has signed for it:

```bash
./agent-demo candidates classify@1.0
```

```text
pkg:support/classify@1.0?model=gpt-oss-20b
The same step, made with gpt-oss-20b, a smaller model.
It may not be sent a customer's ticket as it is, only one that is anonymised and card-free.

The planner found a recipe that uses it. Nobody drew this; the contracts say where each step fits:
  anonymise  ->  card-check  ->  classify  ->  extract  ->  policy  ->  draft  ->  refund-rule
It added anonymise and card-check to keep to the terms. The data team wrote them for something else.

That recipe, against the one customers get today
Compared on 281 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       2
  refund outside window  45        45  0     1       0         no customer may be worse off
  partial refund         30        30  0     0       1
  delivery               60        60  0     0       1
  account                40        40  0     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 271 replies, 268 of them word for word the same. The judge hasn't been
recorded reading the other 3 yet.

A ticket costs $0.00164 to answer with it, and $0.00173 today, at list prices. That is over the tickets compared.

Held: nobody has signed for customers' tickets to go to gpt-oss-20b, not even beside what serves; all 281
tickets compared, and nothing holds it.

In a real shop somebody would have to sign for this. Here, to put it on record:
  ./agent-demo permit gpt-oss-20b shadow
```

Nobody added `anonymise` and `card-check` by hand. The smaller model's terms ask for them, and the planner found them. Sign for a
trial, then start it for the data team, who wrote those two steps:

```bash
./agent-demo permit gpt-oss-20b shadow
```

```text
On record, signed by you
Customers' tickets may go to gpt-oss-20b to be answered beside what serves.
  In place of pkg:schema/ticket@1.0, only pkg:schema/placeholder-ticket@1.0 is anonymised, card-free.

Next, what the governor says now: ./agent-demo candidates
```

```bash
./agent-demo approve try-classify-1.0-gpt-oss-20b --as data
```

```text
Approved by you for data: try-classify-1.0-gpt-oss-20b
Added to the catalogues:
  pkg:catalogue/support-workshop, change 28: pkg:outcome/support-reply@1.3
  pkg:catalogue/support-workshop, change 29: pkg:support/classify@1.0?model=gpt-oss-20b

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
ticket before the smaller model saw it.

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
  In place of pkg:schema/ticket@1.0, only pkg:schema/placeholder-ticket@1.0 is anonymised, card-free.

Next, what the governor says now: ./agent-demo candidates
```

```bash
./agent-demo approve publish-classify-1.0-gpt-oss-20b
```

```text
Approved by you: publish-classify-1.0-gpt-oss-20b
Added to the catalogues:
  pkg:catalogue/support, change 76: pkg:support/classify@1.0?model=gpt-oss-20b
  pkg:catalogue/support, change 77: pkg:outcome/support-reply@1.3
```

## 8. Code in place of a model

Once the facts are known, finding the clause is counting days and adding up prices. So `policy@1.3` is code:

```bash
./agent-demo candidates policy@1.3
```

```text
pkg:support/policy@1.3?lang=java, against pkg:support/policy@1.2?model=gpt-oss-120b
It is code: no model is asked, so this step costs nothing and says the same every time.

Compared on 281 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
  refund in window       60        60  0     0       2
  refund outside window  45        45  0     2       0         no customer may be worse off
  partial refund         30        30  0     1       1
  delivery               60        60  0     2       1
  account                40        40  0     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 272 replies, 272 of them word for word the same.

A ticket costs $0.00102 to answer with it, and $0.00164 today, at list prices. That is over the tickets compared.

Ready to be tried beside what serves: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside the version that serves. Customers go on
getting today's answers.
It rests on this:
  On 281 of the 281 tickets of pkg:evals/support-tickets@1.0?hash=1ce21609c58d,
pkg:instance/policy-1.3?host=agent-app gains 5 and loses 0 against pkg:instance/policy-1.2-50e6794616da, with
4 unsteady.
  A thousand tickets cost $1.02 with it, and $1.64 today.
  Answering the 20 live tickets that a trial needs, beside what serves, costs about $0.020.
To approve it: ./agent-demo approve try-policy-1.3
```

```bash
./agent-demo approve try-policy-1.3
```

```text
Approved by you: try-policy-1.3
Added to the catalogues:
  pkg:catalogue/support-workshop, change 30: pkg:outcome/support-reply@1.4
  pkg:catalogue/support-workshop, change 31: pkg:support/policy@1.3?lang=java

Next, live tickets for both to answer: ./agent-demo live
```

```bash
./agent-demo live
```

```text
Live tickets: 21 of 21 answered
  ticket  the customer is told                the new version would say
  ...
  L-003   hand to a person, clause 8          answer, naming no clause            different
  L-012   refuse, clause 2                    refuse, clause 1                    different
  L-014   refuse, clause 1                    hand to a person, clause 7          different
```

Read them, and say what you think. The guide's answers:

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
./agent-demo approve publish-policy-1.3
```

```text
Approved by you: publish-policy-1.3
Added to the catalogues:
  pkg:catalogue/support, change 78: pkg:support/policy@1.3?lang=java
  pkg:catalogue/support, change 79: pkg:outcome/support-reply@1.4
```

## 9. Fewer calls, every safeguard kept

The first two steps both read the same message, so one prompt could do both jobs. The first attempt is held:

```bash
./agent-demo candidates read@1.0
```

```text
...
Compared on 45 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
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
pkg:support/read@1.1?model=gpt-oss-20b
One step that does the work of classify and extract, made with gpt-oss-20b, a smaller model.
It may not be sent a customer's ticket as it is, only one that is anonymised and card-free.

The planner found a recipe that uses it. Nobody drew this; the contracts say where each step fits:
  anonymise  ->  card-check  ->  read  ->  policy  ->  draft  ->  refund-rule
It asks a model 2 times for each ticket. Today it is 3.

That recipe, against the one customers get today
Compared on 281 of 281 tickets, those both have been recorded answering.

  slice                  compared  of  lost  gained  unsteady
  refund in window       60        60  2     1       2
  refund outside window  45        45  0     1       0         no customer may be worse off
  partial refund         30        30  1     2       1
  delivery               60        60  2     1       2
  account                40        40  1     0       0
  hand to a person       46        46  0     0       0         no customer may be worse off

Lost: answered right today, and wrong by the new version. Gained: the other way round.

The wording, where both decided right: 268 replies, 145 of them word for word the same. The judge hasn't been
recorded reading the other 123 yet.

A ticket costs $0.00079 to answer with it, and $0.00102 today, at list prices. That is over the tickets compared.

Ready to be tried beside what serves: all 281 tickets compared, and nothing holds it.

The governor proposes: Answer live tickets with it too, beside the version that serves. Customers go on
getting today's answers.
It rests on this:
  On 281 of the 281 tickets of pkg:evals/support-tickets@1.0?hash=1ce21609c58d, the recipe with
pkg:support/read@1.1?model=gpt-oss-20b gains 5 and loses 6 against pkg:outcome/support-reply@1.4, with 5
unsteady.
  A thousand tickets cost $0.79 with it, and $1.02 today.
  It asks a model 2 times for each ticket, and the recipe that serves 3.
  The recipe that serves promises what isn't due on 2 tickets, and this one on 2 (T-0139, T-0305).
  Answering the 20 live tickets that a trial needs, beside what serves, costs about $0.016.
To approve it: ./agent-demo approve try-read-1.1
```

Look at the recipe. `anonymise`, `card-check` and `refund-rule` are all still in it, because each does something that a step or a
reply requires. The planner can't leave one out.

```bash
./agent-demo approve try-read-1.1
```

```text
Approved by you: try-read-1.1
Added to the catalogues:
  pkg:catalogue/support-workshop, change 32: pkg:outcome/support-reply@1.5
  pkg:catalogue/support-workshop, change 33: pkg:support/read@1.1?model=gpt-oss-20b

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
Added to the catalogues:
  pkg:catalogue/support, change 80: pkg:support/read@1.1?model=gpt-oss-20b
  pkg:catalogue/support, change 81: pkg:outcome/support-reply@1.5
```

## Where that leaves you

```bash
./agent-demo evals
```

```text
The eval set: 281 tickets with known answers, through pkg:outcome/support-reply@1.5

  slice                  tickets  recorded  right  wrong  unsteady
  refund in window       60       60        52     6      2
  refund outside window  45       45        44     1      0
  partial refund         30       30        29     1      0
  delivery               60       60        55     4      1
  account                40       40        39     1      0
  hand to a person       46       46        46     0      0

Of the 13 wrong: 5 were handed to a person, though the policy answers them; 1 had the right decision on the
wrong clause, or none; 7 were wrong in another way.
A ticket costs $0.00079 to answer, at the model's list price.

To see a slice's mistakes: ./agent-demo evals "refund outside window"
```

| | When you started | Now |
|---|---|---|
| Right, of 281 test tickets | 197 | 265 |
| Wrong promises | 24 | 2 |
| Calls to a model for each ticket | 4 | 2 |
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
Recipe pkg:outcome/support-reply@1.5. Each prompt's answer was recorded; no model is called.

  step         answered by                                  its answer
  anonymise    pkg:instance/anonymise-1.0?host=agent-app    took out 1 name
  card-check   pkg:instance/card-check-1.0?host=agent-app   no card number left in it
  read         pkg:instance/read-1.1-55242369f1f9           refund, wants money-back for Steamer basket
  policy       pkg:instance/policy-1.3?host=agent-app       clause 5
  draft        pkg:instance/draft-1.2-2f232e3d2a87          refuse, clause 5
  refund-rule  pkg:instance/refund-rule-1.1?host=agent-app  lets it go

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
2026-12-20 10:06  you approved try-read-1.1
  Answer live tickets with it too, beside the version that serves. Customers go on getting today's answers.
  On 281 of the 281 tickets of pkg:evals/support-tickets@1.0?hash=1ce21609c58d, the recipe with
pkg:support/read@1.1?model=gpt-oss-20b gains 5 and loses 6 against pkg:outcome/support-reply@1.4, with 5
unsteady.
  A thousand tickets cost $0.79 with it, and $1.02 today.
  It asks a model 2 times for each ticket, and the recipe that serves 3.
  The recipe that serves promises what isn't due on 2 tickets, and this one on 2 (T-0139, T-0305).
  Answering the 20 live tickets that a trial needs, beside what serves, costs about $0.016.
2026-12-20 10:06  you approved publish-read-1.1
  Publish it: customers get its answers from now on.
  On 281 of the 281 tickets of pkg:evals/support-tickets@1.0?hash=1ce21609c58d, the recipe with
pkg:support/read@1.1?model=gpt-oss-20b gains 5 and loses 6 against pkg:outcome/support-reply@1.4, with 5
unsteady.
  A thousand tickets cost $0.79 with it, and $1.02 today.
  It asks a model 2 times for each ticket, and the recipe that serves 3.
  The recipe that serves promises what isn't due on 2 tickets, and this one on 2 (T-0139, T-0305).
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

**See whether the judge of replies can be trusted.** A second model reads the wording, and its verdicts are shown but can't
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
| The model's answers, recorded from `gpt-oss-120b` and `gpt-oss-20b` | The shop, its policy, its customers and their tickets |
| The counts, the comparisons and what the governor proposes | The signatures. With real customers' words, the agreement would have to be real |
| The tokens each answer took. Costs use the providers' list prices | The coding agent's deliveries were written beforehand, the first with a gap on purpose |
