# Data Pipeline Demo, Act 3: One Late File

**Status: slices 0 to 4 built, so finished, 22 December 2026.** What the user has decided is marked. The rest are suggestions, including every name, date and number.

Act 1 reshaped one pipeline. Act 2 followed expectations that rest on people outside. This act is about **pipelines that rest on each other**: how trouble in one reaches the others early, and what each makes of it. *Decided by the user: show how the individual pipelines connect into a network, with "in danger" passed up to a dependent pipeline, told through one shop's late file.*

## The idea

**To the next pipeline, a pipeline is an outsider.** Something is expected of it, and it says early when that is in danger. Act 2's wholesaler already does this, so the same model should serve between our own pipelines.

**The signal says what happened. It doesn't say what it means.** Each dependent pipeline works that out for its own expectation:

| Response | When |
|---|---|
| **Absorb it** | There is time to spare, or it can go on with what it has |
| **Pass it on** | Its own expectation is now in danger too |

**What to do about it belongs to the specification** (*decided by the user*). An outcome's expectation already names its unhappy actions, such as hold, tell the owners or hand it to a person. Sending something marked as short could be another. So the signal needs no actions of its own. *Also decided: in this act it is enough to show that an expectation is at risk.*

A dashboard that turns everything red after one failure is no help. Neither is one that stays green until each thing fails in turn.

## What happened before slice 0

Tried on 21 December 2026, by taking Leeds' file for 28 February away in a scratch copy and running the month:

- **Nothing notices.** Intake lands whatever files there are, and "complete" means only that every row it read has its fields. Nothing says that a file is owed.
- **Every expectation says met,** the night's report and the sales by book among them, and both are short of a shop.
- **The wrong figures leave the building.** The popularity report said 46,153 copies where the right number is 46,511. The accountant was sent February's totals, worked out from the same night.

A whole night missing is already handled: neither the VAT totals nor the popularity report is sent, and the shelves name the night. What is missing is knowing that a night is short, and hearing about it before the day something is due.

## The story

It starts from a run of February with one file held back. Act 2's tour, guide and dates stay as they are.

**Monday 1 March, 06:00.** Five shops' files came for the night of 28 February. Leeds' didn't. One cause, and what each makes of it:

```text
Leeds' file                      LATE
  The night of 28 February       held: a shop is missing
    Daily sales report           LATE, and not met at 07:00: due this morning, and never sent short
      Sales by book              LATE, for the same reason
        Popularity report        IN DANGER: due Wednesday 3 March
        VAT figures              on track: due 31 March, so there is time
```

**Tuesday 2 March.** Leeds says that its file will come by 06:00 on Wednesday. That is their word, and the popularity report can still be made by noon that day, so its danger is lifted by the new date. Had they said Thursday, as York does, it would have stayed.

**Wednesday 3 March.** The file comes and is checked. The night is run, the sales by book are added, and everything that waited goes on, in order. The danger clears along the way it came. The night's report stays not met, because it was late.

**The question at the end:** what did one late file touch, and who heard of it before it hurt them?

## How it could work

- **Each shop owes a file each night,** as an open expectation, like the suppliers' weekly lists.
- **An outcome says what it rests on,** in the catalogue: which outcome, for which cycles (the VAT rests on every night of its month), and how long it needs once it has them.
- **The latest that will do** is worked back from the day it is due, less the time needed. The popularity report needs hours. The VAT needs about a week with the accountant.
- **When it will come** is the last word we were given, or, with no word, the date we would give up on it.
- **In danger** is when the second is after the first. So the same signal puts one expectation in danger and leaves another on track, and no pipeline needs to know about any other than those it rests on.
- **Worked out, not stored,** like every other state. What is recorded is that it was noticed, once, with where the trouble started, so the popularity report can say "because Leeds' file is late".

The rules belong in `:expectation`, tested with something neutral, such as a dinner whose courses rest on one late delivery.

## Slices

| Slice | What it adds | What you can see |
|---|---|---|
| 0 | Each shop owes a file, and a night that is short is held | A missing file is noticed, and nothing wrong leaves |
| 1 | Outcomes say what they rest on, for which cycles, and how long they need | The network, with everything on track |
| 2 | Danger travels along it, is absorbed or passed on, and clears | The late file's effects, and why each differs |
| 3 | A picture of the network, morning by morning | The danger moving through, and clearing |
| 4 | The tour, the guide and the article | The whole story |

Slice 0 is worth having whatever becomes of the rest. Slices 0 to 2 are already a demo.

## Decided

- **The daily sales report is held when a shop's file is missing** (*the user*): late, and never wrong, which is what act 1 told the board to expect.
- **The action is part of the specification** (*the user*), so another outcome could be sent marked as short, or go to a person. Hold is the only one needed here. The daily sales report's specification names `tell-owners` and `hand-to-person` today, and not `hold`, so slice 0 adds it, in the entries this act appends to the run's catalogue: act 1's catalogue stays as it is.
- **Showing the risk is enough** (*the user*). Nothing is proposed or chosen in this act.

*Still a suggestion: that this is act 3,* since it uses acts 1 and 2's pipelines as they are.

## Progress

- **Slice 0, 21 December 2026.** Each shop owes a file every night, and a night short of one is held.
  - **It starts when it is asked for,** with `./pipeline-demo shops`, which publishes `shops.yaml` (one outcome asked of each shop, all serving "every shop's file is in") and adds `hold` to the daily report's specification. Acts 1 and 2 are unchanged without it, so **act 2 on its own still has the gap.**
  - **Intake holds the night,** by a fact of its own, `every-shop`. The hold itself is Intake's rule: it doesn't read the specification's `hold`, which only says so. Another action would need the two joined up.
  - **A missing file is forced** with `./pipeline-demo night 2027-02-28 --without leeds`, since every file is really there. Any shop and any night will do. Chased, the shop sends it some days later (`outsiders/the-shops/late-files.csv`; a day, until slice 2).
  - **The night is run as soon as its last file is in,** and dated by when that was, so the report stays late. The VAT totals and the popularity report then go the same morning, the second with the right 46,511 copies.
  - **Every night's files would be a long list,** so a night whose files all came in time isn't shown once it is past.
  - A report that arrives a day late now says which day, where it said only the time.
  - Not done: nothing passes from one pipeline to the next yet. On the Monday the popularity report says "on track", though it is due on Wednesday and can't be made. A night held in the middle of a month and delivered after the next one would be what the live name shows until the night after.
- **Slice 1, 21 December 2026.** Each outcome says what it rests on, and `./pipeline-demo network [day]` shows what those come to.
  - **The `rests` aspect** names the others, which of their cycles are meant (the same night, or each day of the month), how long the outcome needs once they are there, and what it could go on without. `Rests` in `:expectation` reads it, and works back the latest that will do.
  - **Nobody holds the network.** Each says only what it rests on itself, and `Network` works out the rest each time it is asked. Outcomes that rest on each other in a circle are refused then.
  - **How long each needs:** the report an hour, the sales by book half an hour, the popularity report six hours (*a suggestion:* for a person to look), the VAT a week. So the VAT can wait for February's nights until 24 March, and the popularity report until noon on Wednesday 3 March.
  - **It took over from `uses.yaml`,** which now says only what each outcome is called, and what isn't an outcome's to say. `touches` and `without` read the same aspect, so there is one answer to what rests on what.
  - **The sales by book rest on the report's run,** since they start from the orders staged in it. The first sketch had the two side by side.
  - **The shelves aren't in it.** They are worked out when somebody looks, and nobody expects them of us, so there is nothing to put in danger.
  - A run started before this carries on: for an outcome published without the aspect, the demo's own files are read in its place.
  - Not done: every state shown is still each pipeline's own. Nothing passes along until slice 2.
- **Slice 2, 21 December 2026.** A late file reaches each pipeline that rests on it, and each works out what it means for its own expectation.
  - **What travels is a `Delay`** (in `:expectation`): what is late, where it started, the last word on it, and until when. It says nothing of what to do. `Rests.heldUp` absorbs it if it ends in time, and if not it is passed on, later by what this pipeline needs.
  - **On the Monday** the same night is missing for both. The popularity report is in danger, since it can wait until Wednesday noon and the night may not be here until Thursday 07:30. The VAT can wait until 24 March, so it says nothing.
  - **A shop's word lifts it.** Leeds now says on Tuesday that its file will come on Wednesday morning, so the danger is over a day before the file is here. York says Thursday, so there it stays, and on Wednesday the report's expectation isn't met. This moved Leeds' file from Tuesday to Wednesday, so that each morning shows one thing.
  - **A word is good until it is past.** If the time they gave goes by with nothing here, it counts for nothing, and the danger is back. It moves no deadline of ours.
  - **Noticed once, with where it started,** in the open expectations' log: `in-danger` with its `cause`, and `cleared` when it is over. Where each stands is still worked out each time, so any earlier morning can be asked for.
  - **A night that stopped for another reason, or was never run,** has no date to come by, so nobody can say when it will be here, and what rests on it is in danger whatever time it has.
  - Put right with slice 3: the accountant was chased on the morning York's late totals were sent, for not saying it had them.
- **Slice 3, 21 December 2026.** `./pipeline-demo picture [from] [to]` draws the network, morning by morning, on one page.
  - **One picture for each morning that something changed,** from the one before the trouble until it was over: four each for Leeds and York. Mornings that look the same are drawn once, and named.
  - **It shows where the danger stops.** On the Monday the same lateness reaches the popular books and stops short of the VAT, which has time for it.
  - **Only a drawing.** `scripts/network_picture.py` asks the app about each morning (`GET /network?day=`) and works out nothing about where anything stands, so no new record is kept.
  - **Nobody is chased for what we asked for late.** York's pictures showed the VAT late for one morning, 4 March, because the accountant should have said by the 3rd that it had totals we sent only on the 4th. A milestone may now say `at-least`, how long they are given to answer from being asked: two and a half days for the accountant, which is what it had already when we were on time.
- **Slice 4, 22 December 2026.** The tour, the guide and the article.
  - **`./pipeline-demo tour network`** tells it in five panels from a fresh run, in about four minutes: February runs quietly, without act 1, and Leeds' file is late. Nothing is proposed, so the reader only watches. Act 2's tour, guide and dates are unchanged.
  - **`docs/network-guide.md`** walks it by hand, with every output captured by a script from a fresh clone, and ends with York, whose word comes too late.
  - **`docs/articles/one-late-file.md`**, a first draft for the user to edit, with two pictures drawn by the demo itself (`docs/articles/images/network/make.py`).

## Not in it

- **Other actions on a short night,** such as sending the report marked, or routing it to a person. The specification is where they would go.
- **Separate apps.** The pipelines stay in one app and speak only through these signals, so that running them apart later changes no idea.
- **Choosing between two expectations** when only one can be met.
- **Demands going the other way,** such as asking Leeds to hurry because the popularity report needs it by Wednesday. The dates worked out here would make it possible.
