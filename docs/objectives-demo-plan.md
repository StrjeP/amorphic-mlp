# Objectives Demo: Plan

**Status: draft.** Nothing is built. What the user has decided is marked; the rest are suggestions, including the name, the company, the times and the amounts.

A sixth demo in this repo. Its working name is **First Things First**. In the series: *Moving the work* changes shapes safely, *Reshaping the pipeline* proposes the shape, *Judging the answer* adds what the shape lacks, *Making room* sees a shortage coming, *Patched by Friday* changes by somebody else's date, and this one has more to do than time to do it in, so it has to know what matters.

Like the others, it has its own app, environment and tour, and takes ideas, not code, from them. It brings in two articles of the series: *MRP II: Putting the Graph of Demands to Work* and *Amortising a Graph of Demands*.

## Intention

The reader is in charge of the night's data work at a chain of shops. Four things must be ready by morning: what to order for the shops, the day's offers, the suppliers' payments and the sales report. They share much of the same work, and one machine does all of it.

On most nights everything fits. Then the sales file comes late, and something has to give.

The usual answer is a list of jobs with fixed start times, and an alarm when one fails. The alarm names a job. It doesn't say which morning objective is in danger, what that is worth, or what to do first. **This demo starts from the objectives and works back.**

The reader wants three things:

1. **To know, at any moment, which objectives will be met,** and what is holding up any that won't.
2. **When not everything fits, to lose the least that matters to the business.**
3. **To do no work twice,** and pay for no more than is needed.

## What this demo shows that the others don't

| | The other demos | This demo |
|---|---|---|
| How many outcomes | One at a time | Several, sharing work and competing for time |
| What starts the plan | What is there, or what has changed | What is wanted, and by when, worked backward |
| What decides between two good choices | Cost | What each is worth to the business |
| What the reader watches | The state of a version, a report or a service | Progress towards each objective |
| Where they watch it | The terminal | One page in the browser |

*Reshaping the pipeline* is the nearest. It asks what shape one report should have. This one takes the shapes as given, and asks what to do next.

## The story in numbers

Worked out on 20 December 2026 by a trial script that tries every possible order of the work. One machine, one job at a time, and a job once started is finished.

**The objectives**

| Objective | Due | What being on time is worth | Why |
|---|---|---|---|
| **Supplier payments** | 04:30 | £4,000 | The bank's cut-off; after it the discount is lost |
| **Shop orders** | 05:15 | £30,000 | The lorries are loaded then; after it the shelves are empty |
| **Offers** | 07:00 | £6,000 | Customers see them when the shops open |
| **Sales report** | 08:00 | £500 | Read at the morning meeting |

**The work**

| Step | Takes | Needs | Latest safe start | Worth of what waits on it |
|---|---|---|---|---|
| **clean-sales** | 60 min | the sales file | 02:30 | £36,500 |
| **forecast** | 75 min | clean-sales | 03:30 | £36,000 |
| **shop-orders** | 30 min | forecast, the stock file | 04:45 | £30,000 |
| **offers** | 45 min | forecast | 06:15 | £6,000 |
| **match-invoices** | 60 min | the invoice file | 03:15 | £4,000 |
| **payments** | 15 min | match-invoices | 04:15 | £4,000 |
| **sales-report** | 45 min | clean-sales | 07:15 | £500 |

The last two columns are the heart of the demo, and nobody types them in. The **latest safe start** comes from walking back from each due time. The **worth** comes from walking forward to every objective a step leads to. `clean-sales` has no value of its own, and it is the most valuable work of the night.

**Sharing.** If each objective did its own work, the night would take 525 minutes. Shared, it takes 330. Without sharing, not everything fits even on an ordinary night.

**No simple rule is right on both nights**

| Rule | An ordinary night (sales file at 00:30) | A late night (sales file at 02:00) |
|---|---|---|
| In order of arrival | Payments late: £4,000 lost | Shop orders late: £30,000 lost |
| Soonest due first | Everything on time | **Shop orders late: £30,000 lost** |
| Most valuable first | **Payments late: £4,000 lost**, though everything fits | Payments late: £4,000 lost |
| **Planned back, with value** | Everything on time | Payments late: £4,000 lost, the least possible |

This was worth checking first. In an earlier set of times, "soonest due first" did just as well as value on every night, and the demo would have proved nothing. **Value only matters when something has to slip.**

**The moment it turns on.** On the late night, the machine is free at 02:30. Two jobs are ready:

| | Pay the suppliers | Clean the sales |
|---|---|---|
| Takes | 15 minutes | 60 minutes |
| Due | soonest, at 04:30 | it has no due time of its own |
| If it goes first | the shop orders are 15 minutes late | the payments miss the cut-off |
| Which loses | £30,000 | £4,000 |

A quarter of an hour, on the job that looks most urgent, would cost £30,000.

**Or buy time.** A second machine, rented for an hour at 02:30, makes the payments as well, and nothing is lost. At an invented £12 an hour that is easily worth it. On an ordinary night the same £12 buys nothing.

## The page

*The user asked for a simple UI if possible.* It is possible: one page, served by the demo's own app, with no framework and nothing to install or build.

```text
 First Things First          02:30      Late night: the sales file came at 02:00

 OBJECTIVES                  due     expected    worth
 ! Shop orders               05:15   05:15       £30,000   AT RISK   no time to spare
 x Supplier payments         04:30   05:30        £4,000   WILL BE LATE, by 1 h
 - Offers                    07:00   06:15        £6,000   on track, 45 min to spare
 - Sales report              08:00   07:00          £500   on track, 1 h to spare

 THE WORK                                                  now
 sales file  ──> [clean-sales] ──> [forecast] ──> [shop-orders]
                       │                └───────> [offers]
                       └──> [sales-report]
 invoices    ──> [match-invoices: done] ──> [payments: waiting]

 WHY THIS ORDER
 clean-sales goes first. Payments would take 15 minutes, and those would make the shop orders late.
```

- **Objectives come first, jobs second.** A person asks "will the shops get their orders?", and a list of jobs doesn't answer that.
- **"Expected" is a forecast,** worked out again each time something arrives, finishes or overruns. There are no percentages: 80% done says nothing about whether it will be on time.
- **Choosing an objective** lights up the work it is waiting for, and shows the one step holding it up.
- **Every state is a word and a mark,** never only a colour.
- **It only shows things.** Approvals stay in the commands at first (question 3).
- **The same facts are in the terminal** (`./objectives-demo progress`), so the demo can be followed and tested without a browser.

## Storyboard sketch

### Act 1 · One night

| # | Panel | What the reader sees |
|---|---|---|
| 1 | **What is wanted?** | Four objectives, each with a due time, what it is worth, and who says so |
| 2 | **Worked backward** | From each due time back to the files. Every step gets a latest safe start, and the shared ones are done once: 330 minutes against 525 |
| 3 | **An ordinary night** | The page, as the night passes. Each finished step wakes whatever was waiting for it. All four are on time |
| 4 | **The file is late** | Nothing has failed yet, and the page already says which objectives are in danger and which aren't |
| 5 | **What goes first?** | 02:30, two jobs ready. The reader says which, then sees what each choice would lose |
| 6 | **Or buy time** | The governor offers a second machine for an hour: £12 to save £4,000. The reader decides |

### Act 2 · Over the weeks

| # | Panel | What the reader sees |
|---|---|---|
| 7 | **Not every file is good** | Sometimes the sales file is bad and must be cleaned twice. How often is measured, and the plan keeps that much time or money in hand |
| 8 | **The figure drifts** | Bad files become more common. The system doesn't only keep more in hand: it names the source that needs looking at |
| 9 | **One more objective** | Somebody wants a waste report by 07:30. It joins at one point, the rest of the graph doesn't change, and the reader sees before agreeing whether anything else becomes late |
| 10 | **What it came to** | Objectives met, value kept and lost, what was rented, and each decision with its reason |

Panel 5 is the one to design everything else around.

## Three rules

- **Value sets the order. It never lowers the bar.** A valuable result that fails its checks isn't delivered, however close the time is. This is the rule from *Patched by Friday*.
- **A value has an owner.** The business says what an objective is worth, by name, in the catalogue. The system adds values up and never makes one up. Where nobody has said, it asks, as *Making room* does.
- **What will be late is said early,** to the objective's owner, with the reason. Choosing to be late is a decision, and it is recorded.

## Decided

1. **The next demo is a broader data processing one,** to show MRP II and the observability of progress to objectives (the user, 20 December 2026).
2. **A simple UI, if possible** (the user, 20 December 2026).
3. **Work can be prioritised by business value** (the user, 20 December 2026, while finishing *Patched by Friday*, which leaves it out).
4. **The story is a night at a chain of shops** (the user, 20 December 2026). A finance month end was the other choice: closer to real data work, and slower to explain.

## Suggested

5. **An objective is an outcome with a due time, a worth and an owner.** Outcomes, deadlines and owners exist. What it is worth is a new aspect.
6. **The same step sent the same data is one piece of work,** whichever objectives want it. That is how sharing is found, with nobody listing it.
7. **Worth is in pounds, on time or not at all, to begin with.** A report that is an hour late may still be worth something, but that needs a curve, and the first story doesn't.
8. **The plan is made again when something happens:** a file arrives, a step finishes or overruns. Not on a timer.
9. **A job that has started is finished.** Nothing is interrupted.
10. **It may wait on purpose.** If a more valuable job can't start for a few minutes, leaving the machine idle can be right. The demo says so when it happens, because it looks like a fault.
11. **The steps process real, small files and the minutes are simulated,** as the nights are in the other demos. A night passes in about a minute, and can be paused.
12. **Every order is tried while the graph is small.** With seven steps that takes no time. The plan says when that stops being possible, and doesn't claim to have solved scheduling.
13. **Names.** `objectives-demo-app/`, `objectives-demo-env/`, `./objectives-demo`, port 8600.

## What exists and what is missing

| Needed | Today | Missing |
|---|---|---|
| Outcomes made of steps | Recipes, and the planner that devises them | Several recipes put together into one graph, with shared steps found |
| A due time | `Expectation` has a time to chase and a time to give up | Due times that flow back to each step |
| What a step costs | Named measures on a version (`Cost`) | Minutes as one of them, and what was measured beside it |
| What a thing is worth | Nothing | A worth on an outcome, with its owner, added up forward through the graph |
| Deciding what runs next | The composer runs a recipe as soon as its steps are ready, with as many side by side as it can | Choosing, with a limited number of machines |
| Reusing work already done | Datasets have an id and a hash | Attaching to work that is running or finished (spec 04 leaves it out) |
| One step waking the next | Inside one recipe | Across several |
| How often a source is bad | Quality facts on each run; `:measure` keeps measurements and draws a line | A rate, its usual limits, and noticing when it leaves them |
| Seeing progress | Commands that print where things stand | A page |

Most of the new framework work is one project, perhaps `:schedule` (`amorphic-systems/schedule`): the joined graph, the two walks, the choice of order and the forecast for each objective. Its tests would be a kitchen on a busy evening, with several dishes sharing a sauce and one cooker.

## Slices

Each slice ends with the other demos' tours still passing unchanged. Framework work is general, tested with neutral examples and lands in `amorphic-systems/`; the demo's part lands in `objectives-demo-*`.

| # | Slice | Done when |
|---|---|---|
| 0 | **The test.** The trial script, kept in the repo, with the four rules on both nights, and a rough page fed by its output | The tables above come out of it, and a person who hasn't seen the plan can say from the page which objective is in danger and why. **Then we decide whether to go on** |
| 1 | **A night of work.** The app, the files, the seven steps as catalogued capabilities, the simulated clock | `./objectives-demo run` takes an ordinary night and all four results are right |
| 2 | **Worked backward.** Objectives with a due time and a worth; one joined graph; the latest safe start and the worth of each step | Panels 1 and 2 |
| 3 | **The page.** Objectives, the work and why, kept up to date as the night passes | Panels 3 and 4 |
| 4 | **What goes first.** The order chosen by what it would lose, made again when something happens, with its reason | Panel 5, and the four rules side by side |
| 5 | **Buying time.** A second machine, offered only when it is worth it | Panel 6 |
| 6 | **Not every file is good.** The rate measured, time kept in hand, and drift noticed | Panels 7 and 8 |
| 7 | **One more objective.** A new demand attached at one point, its effect shown first | Panel 9 |
| 8 | **What it came to, then the tour, guide and article** | Panel 10, and a newcomer can follow it without reading the code |

Slices 0 to 4 are worth showing alone.

## Questions

1. **The name.** *First Things First*, or something nearer the others, such as *Ready by Morning*?
2. ~~**Is a night at a chain of shops the right story?**~~ Yes (decision 4).
3. **Should the page have buttons?** (slice 3) *Suggested:* not at first. Answering panel 5 on the page itself would be the best first one.
4. **How is keeping time in hand shown to be worth it?** (slice 6) If the second machine can always be rented on the spot, there is no need to plan for bad files. It may have to be booked by midnight. To be worked out with numbers, like the rest.
5. **What if the owners' values are wrong, or inflated?** *Suggested:* show each beside what was lost when that objective was last late. Settling arguments between owners is out of scope.
6. **Should cheaper hours be in it?** The article's example waits for a cheaper machine when there is time to spare. *Suggested:* leave it out unless panel 6 needs more to it.

## Out of scope

- **Solving scheduling.** Large graphs need methods that don't try every order. There are good tools for that, and one could sit behind the same question.
- **Interrupting jobs,** and moving them between machines.
- **Replacing a scheduler or an observability product.** The page shows progress to objectives, and not logs, traces or machine health.
- **Real money.** Every amount is invented, and the tour says so.

## Progress

| Slice | Notes |
|---|---|
| 0 | Not started. The numbers above came from a trial script outside the repo, on 20 December 2026 |
