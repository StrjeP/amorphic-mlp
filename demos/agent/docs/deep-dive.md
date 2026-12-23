# Deep dive: why each step works

[The demo's page](../README.md) tells the first two stories in short, and `./agent-demo tour fix` and `./agent-demo tour judge` show them happening. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

The rest of the story is in [the article](article.md).

## Knowing which answers are right

Two good replies are never worded the same, so replies can't be compared as text. What can be compared is what each one decides: refund, refuse, pass to a person, and which of the shop's rules that rests on.

The shop's returns policy has eight rules, called **clauses**. The right decision for each of the 281 test messages was worked out from them. A customer's message is called a **ticket**, and it counts as right only if both the decision and the clause are.

The tests are sorted into six kinds of ticket, and each is scored by itself. Otherwise a problem with one kind of customer could hide behind a good average.

![Today's pipeline: good on most kinds of ticket, poor on two](images/scores.svg)

## Finding where it goes wrong

The four steps are called **classify**, **extract**, **policy** and **draft**. Each step's answer is kept, so a wrong reply can be traced back to the step where it went wrong.

All 27 wrong answers to late requests start at the third step, **policy**, which said that no rule applied. Its prompt never says what to do when a request comes too late. So the last step was left without a rule, and made something up.

![One wrong reply, traced back to the step that caused it](images/traced.svg)

## Who wrote what

The new prompts for **policy** were written by the **refiner**, an AI that is shown some of what a step got wrong. The rest are kept back, to see whether its fix works on tickets it hasn't seen.

The tour leaves out two things about its attempts. Its very first was set aside before it was tested, because it had been taught from another step's mistake. And the second try in the story passed the tests by itself, but was then stopped on a new message. That is why it was tested again, together with the new prompt for the reply.

The better prompt for writing the reply came from outside the system: Claude drafted it while the demo was being built. It is checked in the same way as the refiner's, and a prompt written by you would be too.

The two are judged together because each depends on the other. One step finds the rule, and the other does what it says.

## Counting harm

A better total can hide harm to particular people. So the old and new versions answer the same tickets, and each customer whose answer changes is counted:

- **Gained:** wrong today, and right with the new version
- **Lost:** right today, and wrong with the new version

The part of the system that weighs this up is called the **governor**. When a version does too much harm it is **held**, and you aren't asked to approve it. The governor goes by two rules.

**Where the harm is serious, nobody may be lost.** This covers refunds asked for too late, and tickets that a person must decide. A wrong promise there costs the shop money it doesn't owe, and a promise is hard to take back. The first try was tested only on these two kinds. It lost three customers there, so there was no need to go further.

**Elsewhere, no more may be lost than luck would explain.** An AI's answers vary a little, so losing one or two customers may mean nothing. Suppose the new version were no better and no worse. Then each customer whose answer changed would be as likely to be lost as gained, like the toss of a coin. A version is held if luck would do that badly less than 1 time in 20.

This is how it worked out for refunds asked for in time:

| | Lost | Gained | Luck would do this | So |
|---|---|---|---|---|
| Second try | 5 | 0 | 1 time in 32 | Held |
| Third try | 4 | 0 | 1 time in 16 | Not held |

One customer made the difference. Any limit has to fall somewhere, and this one was set before the results were known. It isn't the last check either: next the new version answers new messages beside today's, and a person compares the two.

## What your approval does

You approve a **trial**, and not a release. The new version answers new messages, called **live tickets**, beside today's version. Customers go on getting today's answers until you approve a second time.

## Judging without the answers

The trial needs at least 20 live tickets, a number set beforehand. Nobody has worked out the right answers to them, so all that can be done is to compare the new version with today's. A better version is meant to decide some of them differently. So counting how many match would hold back the very versions worth having.

Where the two decide the same, there is nothing to choose. Where they don't, a person says which is right. Two answers count as different if they name different rules, even when both refuse:

| The customer | Today's version | The new version | Which is right |
|---|---|---|---|
| Femi: a sale item, 15 days on | promises a refund | refuses, by the sale rule | New |
| Nadia: two armchairs, £620, still wrapped | refuses | passes her to a person | New |
| Mr Birch: a bedside table that broke after five weeks | promises a new one | refuses, as more than 30 days have passed | New |
| Asks where an order is, a day late | refunds the delivery fee, which wasn't asked for | says it will find out | New |
| Gareth: a clock, 39 days on | refuses, naming no rule | refuses, naming the rule | New |
| Oonagh: a used garlic press, 42 days on | refuses, naming no rule | refuses, naming the rule | New |
| Callum: a lampshade, 43 days on | refuses, naming no rule | refuses, but says it was opened, and he said the seal wasn't broken | Either |

Femi's is the one you judge in the tour. The demo's author read the rest beforehand.

One answer that a person calls worse holds the new version, and the governor proposes ending the trial. It isn't averaged against the good ones. The tests already say how it does overall, and the trial is there to find the harm that they missed.

A judgement like this is recorded with the name of whoever made it. If you side with the old answer in the tour, the tour changes it so that the story can go on, and that change is recorded as the tour's.

## Where next

- [The article](article.md): the larger ideas, and what happened to some earlier prompts
- [The guide](guide.md): do each step yourself
- `./agent-demo tour`: the whole story, in about ten minutes
