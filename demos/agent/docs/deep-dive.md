# Deep dive: why each step works

[The demo's page](../README.md) tells the four stories in short, and [the stories in full](stories.md) has every step. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

The larger ideas are in [the article](article.md).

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

## Asking for a step that doesn't exist

Every step says what it needs and what it guarantees, as in [the pipeline demo](../../pipeline/docs/deep-dive.md#finding-a-step-that-adds-nothing). When the new demand is agreed, every reply must be **policy-checked**. The **planner**, the part of the system that works out how to get something made, looks for steps that would guarantee it. It finds none, so it turns the question round, and works out what the missing step would have to say about itself:

| | The missing step |
|---|---|
| Where it goes | after **draft**, which writes the reply |
| What it is sent | the reply and its decision, the rule, the facts, the message and the order |
| What it gives back | the same reply, now known to be policy-checked, or it stops it |
| Whose rules it rests on | finance's |

That description is what a **coding agent**, an AI that writes code, was sent, together with the shop's policy. It wasn't sent the tickets that its code would be tested on.

The demo's code was written beforehand, and its first version treats every item as having 30 days to be returned, when sale items have 14. That gap was left in on purpose.

## Testing the check by itself

The new step is tested first with the right facts for each ticket. Otherwise a mistake could belong to an earlier step, and nobody could tell whose it was. It must let no wrong refund past, and stop no right answer. A version that fails goes no further.

Then the planner puts it in its place, and the whole recipe is compared with today's, customer by customer, like any other change. Here the check depends on the facts that the earlier steps found, and that is where the last mistakes come from:

- **Two wrong promises still get past.** A used kettle and a used yoga mat were taken to be damaged. By those facts a full refund is due, so the check lets them go.
- **One right answer is stopped.** Owen asked for a delivery fee back, because his order came a week late. An earlier step took the day it was due for the day it came. That doesn't match the shop's record, and when the facts don't match, a person must decide.

A check can only be as good as the facts it is given. Stopping a reply is the safer mistake, since the customer waits, but nothing is promised that has to be taken back.

![A step nobody had: asked for, built, held once, then published](images/built.svg)

(The picture is from [the article](article.md), which follows two earlier prompts, so some of its figures differ.)

## Code in place of an AI

The **policy** step finds the clause that applies. Once the facts have been taken out of a message, that is counting days and adding up prices, so it can be written as code. It asks no AI, costs nothing, and says the same every time.

It is judged in the same way as a prompt. On the test tickets it gains 7 customers and loses none. On the new messages it decides 3 of 21 differently, and none is worse. One of those is Mr Birch, whose bedside table broke after five weeks. In the second story, refusing him was judged better than promising him a new table. Now the code passes him to a person, and that is judged better than refusing him. Each trial asks only whether the new version beats today's.

This code shares nothing with the refund check. If they shared a mistake, neither would catch it.

## Conditions on a smaller AI

The steps **classify** and **extract** both read the customer's message. One prompt, on an AI that costs about half as much, does the work of both. That new step is called **read**.

The smaller AI has two conditions attached:

- **It may only be sent messages with the private details taken out.** The step says so itself, as one of its needs. So the planner looks for steps that would meet it, and finds two of the data team's: **anonymise** and **card-check**. A recipe that left them out wouldn't meet the need, so the planner couldn't propose it.
- **Somebody must sign for customers' messages to go to it.** Good evidence doesn't replace permission. A trial and answering customers are different uses, so each has its own signature.

The refund check stays for the same reason. Every reply must be policy-checked, so no recipe without it will do.

![Two calls to a model where there were four, and every safeguard kept](images/safeguards.svg)

The first attempt at **read** was held. One customer who asked too late would no longer have been told so, and that is a kind where nobody may be lost.

[The guide](guide.md) takes a longer way round. It moves **classify** to the smaller AI by itself first, and **read** takes its place two changes later. It ends with the same figures.

## Why level is good enough

The second attempt gains 6 customers and loses 6. None of the 6 is where the harm is serious, and luck would easily explain the difference. The first story used that rule to hold a version back. Here the same rule lets one through that is no better, because it costs less.

Level doesn't mean that nothing changed. There were 2 wrong promises before and there are 2 after, but to different people. The kettle and the yoga mat are now answered correctly. Two others aren't:

- **Colin** slept on a pillow for a week, and is promised all his money back when he is owed 80%. It was taken to be damaged, so the refund check let it go.
- **A customer with a bath mat** is offered 80% when they are owed all of it. The smaller AI took it to be opened, though the message says that it wasn't.

These are two of the 16 tickets that are still wrong, or vary from one run to the next. Each is known by name, so a later change can be tested on it.

## Where next

- [The article](article.md): the larger ideas, and what happened to some earlier prompts
- [The guide](guide.md): do each step yourself
- [The details](details.md): every command and file, and how the answers were recorded
