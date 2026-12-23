# Deep dive: why each step works

[The demo's page](../README.md) tells six stories in short, and each has a tour that shows it happening. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

The larger ideas are in the articles, linked at the end.

## Finding a step that adds nothing

Each step says two things: what it needs, and what it guarantees. Together these are its **contract**. In the first story:

| Step | It needs | It guarantees |
|---|---|---|
| Intake collects | the date | orders with nothing missing |
| Reporting checks again | orders | orders with nothing missing |
| Reporting adds up | orders with nothing missing | the report |

The system goes through the steps in order, keeping track of what is already certain. When it reaches the second step, everything that step guarantees is certain already. So the step can't tell anybody anything new.

It never compares the teams' code. It relies on the contracts being true, which is why a plan is only a plan until it has run. Contracts are kept in the **catalogue**, the list of every step and version there is.

## Planning a shorter way

The part of the system that works out a new way is called the **planner**. It is given the report that is wanted and the contracts of the steps there are. It looks for a way with the fewest readings of the orders, and then the fewest copies. A reading of the whole night's orders is called a **pass**.

![The full pipeline: four teams, nine steps and three copies](images/as-it-is.svg)

In the picture, **dedupe** means taking out orders that were sent twice, and **join** means adding each customer's region. Finding the customer list is the ninth step. It reads no orders, so nine steps make eight passes.

Leaving out the four extra checks brings the passes down from eight to four. Combining steps brings them down to two. Taking out repeats, adding a region and adding up can each be done one order at a time, so each order can go straight through all three. The orders are read once for the three of them, and no copy is needed in between.

That combined step is called a **bundle**. Its contract is worked out from the contracts of its parts, so it is held to the same standard. The teams still own their parts of it.

## Proving it, side by side

The new way runs every night on the same orders, but the board still gets the old report. This is called running in **shadow**. What a report must be, and by when, is its **expectation**: nothing missing, nothing counted twice, and there by 06:00. The new report must also match the old one exactly, seven nights in a row.

On one night that the tour leaves out, a till left the amounts off three orders. Intake's check stopped both ways, and there was no report. That is better than a wrong one, and the night counts neither for the new way nor against it. It also shows why Intake's check stays: it is the one that finds the problem.

## Agreeing to it

The part that reads the evidence and proposes each change is called the **governor**. It can't approve its own proposals. Every team whose steps would be replaced must agree, and each approval is recorded with the evidence that team was shown.

Then one more night has to go well, because an approval rests on evidence from before it was given. On another night the tour leaves out, the new way started late, and its report wasn't there in time. Nothing had failed, and there was no error to find. It was noticed because a report was expected. The approvals no longer matched the evidence, so all four teams were asked again.

Taking over is a small move. The board's report is a name that points to a file, and now it points to the file the new way has already made. Nothing is made again, so the board gets exactly what was compared.

## Keeping the old way

The old way is now the **fallback**. It goes on running in shadow, and going back to it is the same small move in the other direction.

How long to keep it depends on the kind of night. Seven ordinary nights say nothing about a month end, when the orders may look different. So each kind is counted by itself:

| Kind of night | Must go well without the old way |
|---|---|
| Ordinary | 7 in a row |
| Sunday | 2 in a row |
| Month end | 1 |
| Quarter end | 1 |

The numbers are small, to keep the demo short. On a night when the old way isn't needed, it doesn't run at all. Once no kind of night needs it, the governor asks the four teams whether it can go.

The copies are handled in the same way. The place where a team keeps its copy is its **staging**. Once nothing that still runs uses it, the governor asks the team that owns it. Intake's copy stays, because the new way reads from it.

## Changing the answer on purpose

Refunds arrive as ordinary orders with one more column, `refund`. The old step adds up every amount and ignores that column. Nothing is missing and nothing is there twice, so every check passes: the checks were never asked about refunds.

Each refund puts the figure out by twice its amount. A £50 refund is added when it should be taken off, so sales are £100 too high.

The fix is a new version of Reporting's adding up. It can't be judged by whether the report is the same, so it says beforehand what will differ: the sales column, wherever `refund = true`. For each night, the system works out from the orders how far that rule should move each region's sales. Then each figure that differs goes one of three ways:

| The difference is | What happens |
|---|---|
| exactly what the rule accounts for | It is expected |
| in a figure the fix said would change, but by another amount | It waits for a person |
| somewhere the fix never mentioned | It counts against the fix. The demo doesn't show this happening |

Scotland's figure for 12 January was the second kind. It fell by £1,746.52, and the rule accounted for £1,433.92. The other £312.60 came from refunds that one old till had marked `yes`. The fix reads `yes` as well as `true`, so its figure was right, but its rule spoke only of `true`. The team that owns the report checked it, and that is on record.

![Each changed figure: explained by the rule, checked by a person, or neither](images/differs.svg)

The past is corrected in the same way as the present. The fix makes each old night's report again, beside the one the board was given, and the two are compared. Once Reporting agrees, the name for each night points to the corrected report. The old one is kept.

The 50 figures that changed are kept as tests. Any later version must get the same figures for the same nights.

## Depending on somebody else

In the first three stories an expectation lasts for one night. An order takes a week, so its expectation stays **open**: a record of what was asked, of whom, by when, and everything heard since. It is written down before the order is sent, and the order has a number of its own. So the app can stop and start again during the week, and the wholesaler is still asked only once. The tour leaves this out, and the guide does it.

Only one date matters to the shops, which is Friday. The others are worked back from it, so that silence means something early on:

| By | What we expect to hear or see |
|---|---|
| Monday | the order is confirmed |
| Wednesday | it is sent |
| Friday | the books are here, and counted |

Two questions are kept apart. How far has the work got? Will it be done properly, in time? On Monday the work was going on, and Friday was already **in danger**. A system that tracked only the first would have shown nothing wrong.

![One expectation becomes two orders, before anything is late](images/work-you-dont-run/two-orders.svg)

The system can lay out the two ways out and what each costs. It can't know which matters more to you, so a person chooses. The shops still expect the same thing, but now it rests on two orders. The record keeps what was agreed before, what changed and who agreed.

What the wholesaler says moves an expectation along, but can never meet it. Only our own count can do that. How many may be missing is set beforehand, at 2 in every 100, so nobody has to decide on the day whether one short matters.

![Told, and known: only the count meets the expectation](images/work-you-dont-run/told-and-known.svg)

## Checking an expert

The accountant's figures could be wrong in two ways: worked from the wrong numbers, or worked out badly from the right ones. The system can check only the first, and it does so exactly. Every total the accountant used must be one that was sent, and the figures must add up.

For Leeds the purchases were £4.79 too high, which is the price of one copy. The wholesaler's bill was for 160, and 159 had been counted in. Both numbers were on record from the order, so the difference could be explained as soon as it was found.

Here the two questions from the last section point the other way. The work had **failed**, since it didn't pass the check, and the expectation was still **on track**, since the figures weren't due for more than three weeks. So they went back at once for a second try, and nobody had to approve that.

The second way of being wrong stays open, and the record says so. Two names stand behind the figures: yours for the sales and purchases, and the accountant's for the tax. The demo never works out the tax itself, and a person sends each shop's return.

## Waiting on each other

By the last story, your own jobs depend on each other in the same way that you depend on people outside. Each one says two things: what it **rests on**, which means what it waits for, and how long it needs once that is here. From those, the system works back the latest that will do:

| Job | Due | Time it needs | So it needs everything by |
|---|---|---|---|
| Popular books | Wednesday 3 March, 18:00 | 6 hours | Wednesday 3 March, 12:00 |
| The tax | Wednesday 31 March, 18:00 | 7 days | Wednesday 24 March, 18:00 |

The whole chain is never stored. It is worked out whenever somebody asks, so no job needs to know about any but those it rests on.

When a file is late, what passes from job to job is the delay: what is late, and until when. If Leeds has said nothing, "until when" is the day the system would give up on the file, which is Thursday. That is the worst that could happen, so a job that can wait that long is safe whatever comes. Once Leeds answers, its word is used, until the time it gave has passed.

![On Monday the lateness reaches the popular books and stops short of the tax](images/one-late-file/monday.svg)

In the picture, a solid red arrow carries the lateness on. A dashed one, ended by a bar, stops it, because the next job has time to wait.

The nightly report waits because its own expectation says that every shop must be in it. The two monthly jobs only say that they are in danger, or that they aren't. What to do about it is left to you.

## Where next

- **The larger ideas:** the articles on [reshaping the pipeline](article.md), [work you don't run](article-work-you-dont-run.md) and [one late file](article-one-late-file.md)
- [The guide](guide.md): do each step yourself, with both nights the tour leaves out
- [The guide to work you don't run](guide-work-you-dont-run.md): the order and the accountant, step by step, with everybody else the shops depend on
- [The guide to one late file](guide-one-late-file.md): the full table of what waits on what, and a shop that answers too late
