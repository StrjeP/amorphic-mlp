# Capacity Demo: Plan

**Status: built.** Planned, and every slice built (0 to 9), with approvals in advance, 14 December 2026. Act 1, storage, is finished. So is act 2, memory. The decisions the user has made are marked; the rest are suggestions.

**Where its governor lives (22 December 2026).** What it looks for, what its changes do and its wording are this demo's own (`Proposals`, `Programs`, `Standing`). Approving, approvals in advance (`InAdvance`) and the one decision log, `decisions.jsonl`, are the framework's shared governor, `:approval` ([the shared governor plan](shared-governor-plan.md), slice 4).

A fourth demo in this repo, after the pricing tour, the data pipeline demo and the agent demo. Its working name is **Making room**. In the series: *Moving the work* changes shapes safely, *Reshaping the pipeline* proposes the shape, *Judging the answer* adds what the shape lacks, and this one notices that the system is running out of something and makes room before anyone is hurt.

It has its own app, environment and tour, and it takes its ideas, not its code, from the data pipeline demo. Read with `docs/history/data-pipeline-demo-plan.md` (datasets, locations, deadlines, simulated nights) and "Plans and topologies" in `docs/history/planner-plan.md`.

## Intention

The reader is in charge of a system that works. Every night the shops' orders arrive, working copies are made, and a sales report is delivered by morning. The disk is slowly filling, and nobody is looking.

The usual answer is an alarm at 90% and a bigger disk. This demo gives a better one. **The data itself says what may happen to it**, in its specification: how long it must be kept, how quickly it must be readable, and whether it can be rebuilt. So when space runs short, the governor doesn't guess. It picks the cheapest thing that the data's owner already allows, asks where nobody has said, and buys storage last.

The reader wants three things:

1. **The report never misses its morning,** because the shortage is seen weeks ahead.
2. **Nothing is lost that somebody needed,** shown by evidence before anything is deleted.
3. **Pay for no more than is needed.**

## What this demo shows that the others don't

| | The other demos | This demo |
|---|---|---|
| What starts a change | A new version, a better plan, a failed eval | A measurement, followed over time |
| What is changed | Which code answers, and in what shape | What the system runs on |
| What the evidence is | Two answers compared | A forecast, then whether it came true |
| What can't be undone | Nothing: every move has a way back | Deleting, so it has rules of its own |
| What the specification covers | Behaviour | How long data lives, and how quickly it can be read |

## The specification of data

Each kind of data has an entry in the catalogue, with an owner and a `retention` aspect. It states **needs, not actions**. "Keep seven years, quick to read for 90 days" stays true for years; "move to cheap storage" depends on what storage exists and what it costs today.

```yaml
- entry: pkg:dataset/orders
  about: { description: "The shops' orders, as they were sent.", owner: intake }
  retention: { keep: P7Y, quick: P90D }     # kept seven years, quick to read for the first 90 days

- entry: pkg:dataset/working-copies
  about: { description: "Copies made on the way to the report.", owner: reporting }
  retention: { keep: P7D, rebuild: { from: [pkg:dataset/orders] } }

- entry: pkg:dataset/daily-sales-report
  about: { description: "The reports themselves.", owner: reporting }
  retention: { keep: always }
```

Data that doesn't say how long it must be quick must be quick for as long as it is kept, so nothing moves by accident.

What the governor may do follows from that:

| The specification says | So, when space runs short |
|---|---|
| Keep, and must be quick to read | It stays. If it doesn't fit, **add storage** |
| Keep, but no longer needs to be quick | **Move** it to cheaper storage |
| No longer needs to be kept | **Delete** it, once nothing uses it |
| Nothing | **Ask** its owner |

The answer to a question becomes part of the specification, with who gave it and when, so nobody is asked twice. Until there is an answer, the data stays where it is.

### Moving: the name stays, the place changes

Data is reached by its address (`pkg:dataset/orders?id=2026-10-01`), never by a path. A move copies the bytes, checks the copy against the recorded hash, points the address at the new place, and only then removes the original. A reader notices nothing, except that the read may be slower.

The pipeline demo has half of this. Its delivered reports have an id, a hash and a place (`Dataset`), but its working copies are known only by their paths. Here, all the data has an address.

### Deleting: the one move with no way back

A specification that allows deleting isn't enough. The governor also checks that **nothing still uses the data**. Something uses it when:

- a location's name shows it (what people read today);
- a recipe that still runs reads it, or one held as the fallback does;
- other data says it can be rebuilt from it, and must itself still be kept;
- somebody has **reserved** it, such as a person who hasn't finished checking a night. ("Hold" already means that the governor holds a version back.)

This is a real danger, and the pipeline demo has an example. Signing off corrected reports reads Intake's staged orders from past nights, which no contract mentions (`Deliveries.accounted`). If they were deleted, that check would quietly find nothing. So a use that isn't declared is the likeliest way to lose something, and uses must be declared.

A deletion leaves a line behind: what it was, its hash, who approved it, and what it can be rebuilt from. Asking for the data afterwards gives that answer, never a bare "not found".

## The story in numbers

The sizes are measured from slice 0: one night's orders are about 102 KB, and the working copies made from them about 314 KB. The disk is small on purpose, 40 MB, so that months pass in seconds. An old folder of 4.8 MB, `exports-old`, is described by nobody.

| | Disk used | When it fills |
|---|---|---|
| On 3 December 2026, after 64 nights | 31.4 MB of 40 | 24 December |
| Working copies older than 7 days deleted, once | 13.6 MB | 5 February 2027: new copies go on piling up |

Then the business grows. From 25 January 2027 three times as many orders arrive each night. These rows take old working copies to be deleted as they pass 7 days. That takes an approval each time, or one given in advance (decision 5).

| What is done | The result |
|---|---|
| Only the working copies are deleted | Full on 21 March 2027 |
| Orders older than 90 days also move to cheaper storage | Levels off at 38.9 MB: it fits, with under 3% to spare |
| The old folder goes too | Levels off at 34.1 MB |
| The old folder must stay, and stay quick to read | 10 MB more storage is needed, to keep a tenth free |
| None of this, and storage bought instead | 249 MB needed by the end of June, and still growing |

The first table is what the demo does. Left alone, the report fails on Christmas Eve. From the next night it is worse, because there is no room even to keep the shops' orders. The second table is worked out from the measured sizes, and the tour will print what its own runs measure.

### Act 2 in numbers

Measured on 13 December 2026 with a trial program, run under real limits (`java -Xmx`) on this demo's own orders. The demo's own figures, under slice 7 in the progress table, are close to these.

| The night | Orders in the last 90 days | Reading them all at once needs | One row at a time needs |
|---|---|---|---|
| 3 December 2026 (the first 64 nights) | 134,000 | 41 MB | 3 MB |
| 24 January 2027, before the new shops | 188,000 | 57 MB | 3 MB |
| 18 March 2027 | 404,000 | 129 MB | 3 MB |
| 25 April 2027, when all 90 days are large ones | 556,000 | 177 MB | 3 MB |

- **The nightly report needs about 3 MB in total either way,** most of it Java itself. No limit on it would be believable.
- **Both ways of reading make the same report,** every time they were compared.
- **A run takes about a second,** so a few weeks of nights are no trouble.
- **The job fails a little before it is full.** With a limit of 160 MB it ran out on 11 April, but a line drawn to the limit says 17 April: Java can't use every last byte. Keeping a tenth free, as for the disk, gives the warning in time. So the governor acts on that, and never promises the last few nights.

## Storyboard sketch

### Act 1 · Storage

**Panel 1 · All is well, for now.** Orders arrive, the report lands each morning, and each night the system records how full the disk is. Every number is fine today. The line on the chart isn't.

**Panel 2 · Seen three weeks ahead.** The governor draws the line forward: the disk is full on the night of 24 December, so there will be no report on Christmas morning, and after that no room for the shops' orders either. It says what the forecast rests on (the last 14 nights) and what will be hurt (the report, by name).

**Panel 3 · What may go, goes.** Two thirds of the disk is working copies that can be rebuilt and needed keeping for 7 days. The governor has checked that nothing uses them, with one exception: a night that is still being checked by hand, which is reserved. It proposes deleting the rest. You approve, as the owner, and the disk drops from 31 MB to 14 MB. Nothing was bought.

**Panel 4 · Did it work?** The proposal said how much room it would make. The next nights are measured against that, and a new forecast replaces the old one. If less was freed than promised, the governor says so.

**Panel 5 · The business grows.** Three times as many orders arrive. The forecast changes within days. Orders past 90 days no longer need to be quick to read, so the governor proposes moving them to cheaper storage. One is then read by its address: the same content, the same hash, from a slower place.

**Panel 6 · Nobody has said.** A folder called `exports-old` has no specification. The governor can't move it or delete it, so it asks. You answer, as its owner: keep it for a year, and keep it quick, because the accountants open it every month. (Had it not needed to be quick, it would have moved to cheaper storage and nothing would be bought.) The answer is recorded in the catalogue, and it isn't asked again.

**Panel 7 · Buying, last and least.** What must stay, and stay quick, no longer fits with a tenth to spare. The disk would have to hold 44 MB, and storage is sold 10 MB at a time. Now the governor proposes 10 MB, with the price, how long it should last, and what was done first. Without the specification it would have been over 200 MB by the summer. You approve, the disk grows, and the report never missed a morning.

### Act 2 · Memory

*Suggested again on 13 December 2026, after measuring (question 6). The nightly sales report can't carry this act: one night's orders take about 1 MB of memory, and they grow in a single jump. So a second report starts, and it reads far more.*

**Panel 8 · A second report, and a new shortage.** With eighteen shops open, marketing asks for one more report each morning: what each customer has spent over the last 90 days. (That is who the 90 days of quick orders are for.) Its job is a program of its own with a memory limit, and it reads all 90 days at once. Each night replaces an old, small day with one three times the size, so the job needs about 1.2 MB more every night. The governor has seen this kind of line before. It names the night there will be too little to spare, and the report that will suffer.

**Panel 9 · A job that needs less.** The cheapest way out goes first, as with the disk. The catalogue holds another version of the job, which reads one row at a time. It should make the same report in about 3 MB. That is only a claim, so the governor proposes running it beside the current one. Seven nights later, the reports match, and the memory is measured. You approve, and it takes over.

**Panel 10 · Or a bigger one.** If you say no, or the reports don't match, the job has to have more. Memory can't be added to a running program, so this is a replacement: a bigger one runs beside it on the same nights, makes the same report with room to spare, and takes over. It costs more every month, for the same report. Sometimes the answer to "we need more" is a different shape.

Each act ends with the recorded decisions: what was proposed, on what evidence, who approved it, and whether it did what it said.

## Decided

1. **A demo of its own** (the user, 13 December 2026), started from the ideas of the data pipeline demo: simulated nights, a report with a deadline, and data that is counted.
2. **Storage first, memory second** (the user, 13 December 2026).
3. **The data's specification decides** (the user, 13 December 2026). It leads to one of four things: keep it and add storage, move it, delete it, or ask.

The user confirmed three of the suggestions below the same day: the approvals (5), the order of the options (6), and acting 21 days ahead with a tenth kept free (question 2).

## Suggested

4. **The specification states needs, not actions.** How long to keep, how long it must be quick, and what it can be rebuilt from. The governor works out the action from those and from the storage there is.
5. **Every proposal waits for a person at first.** A deletion needs the data's owner. A move or a purchase needs the person in charge. Whoever would have to approve each one may approve a kind of change to a kind of data from then on (the user, 13 December 2026), while approving one, so they have seen what they agree to. It changes who is asked and nothing else. It lapses if the data's specification or owner changes, and anyone may take it back.
6. **The cheapest allowed option goes first:** delete what needn't be kept, move what needn't be quick, ask, then buy. One proposal at a time, with a new forecast after each. A question that nobody answers holds back the purchase, unless the disk would fill meanwhile: then both are shown, and what nobody described is taken to stay.
7. **Uses are declared and checked before any deletion,** and checked again at the moment of deleting, since approval may come days later. Whatever can't be checked counts as in use: an outcome says which data its runs read and for how long (`reads`), and a kind of data that no outcome says it reads is never proposed for deletion.
8. **The disk is a folder with a size limit that the demo enforces.** The files are real, and so are the writes, the copies, the hashes and the failure when it is full. Cheap storage is a second folder, with a delay on reading. Prices are invented, and the tour says so. No Docker and no cloud account.
9. **The forecast is a straight line through the last 14 nights,** which anyone can check with a ruler. It says so when there are too few nights to tell. Seasons and sudden jumps will catch it out, and the demo shows how it corrects itself after the jump in January.
10. **The sample orders are made as each night runs,** the same every time, and aren't kept in the repository: there would be about 270 nights of them. The three times as many orders come from twelve more shops opening.
11. **Names.** `capacity-demo-app/`, `capacity-demo-env/`, `./capacity-demo`, port 8400.

## What exists and what is missing

| Needed | Today |
|---|---|
| Nights, a report and its deadline | `Expectation` and its deadline in `:expectation`, and `DeliveryLog` in `:delivery`. The nights themselves are the pipeline demo's code, so this demo writes a simpler version |
| Data with an address, a hash and a place | `Dataset` in `:delivery`, for delivered reports. Its place is written once. Moving is built in slice 4: `Store` finds an item by its name, wherever it is kept |
| Kinds of data in the catalogue | Built in slice 2: a `DATASET` sort, `pkg:definition/dataset@1.0` and `Retention` |
| Storage in the catalogue | Built in slice 4: locations (`pkg:location/<name>`) have a `storage` aspect with size, delay and price |
| Measurements over time, and a forecast | Built in slice 1: `:measure` (`amorphic-systems/measure`) |
| Uses and reservations | Built in slice 3: the catalogue's `reads` aspect, and `Uses` in the demo. The pipeline demo works out which staging locations are unused, in its own code |
| Choosing and proposing | Each demo's governor has its own rules; proposals, approvals and recorded decisions are a pattern to follow |
| Planning a change to the system | Sketched in `docs/history/planner-plan.md`. Slice 4 builds the first: the order of a move is planned from its steps' contracts |
| Amounts in a plan | Missing. The planner knows named facts, such as "the copy is checked". It can't reason that 10 MB is enough, so the governor does the sums |
| Running two sizes of one job | Shadowing exists, for recipes and for instances. A job with a memory limit, as a program of its own, is new |

## Slices

Each slice ends with the other demos still passing unchanged. Framework work is general, tested with neutral examples, and lands in `amorphic-systems/`.

| # | Slice | Done when |
|---|---|---|
| 0 | **A system that fills up.** The app, the nights, the report, the disk with its limit, made-up orders | `./capacity-demo run` takes a night; left alone, the disk fills and that night's report really doesn't arrive |
| 1 | **Measure and forecast.** Measurements recorded each night; the straight line | Panels 1 and 2: the date is named three weeks ahead, and is right to within a day |
| 2 | **Data that says what it needs.** The dataset sort, `retention`, owners; each kind of data sorted into stay, move, delete or ask | `./capacity-demo data` shows each kind, its size and what its specification allows |
| 3 | **Deleting safely.** Uses and reservations, the proposal, the owner's approval, the line left behind, and the check afterwards | Panels 3 and 4: the reserved night survives, and a read of deleted data says what happened to it |
| 4 | **Moving.** Storage with speed and price; copy, check, point, remove, planned as steps with contracts | Panel 5: a move stopped halfway loses nothing, and the same address gives the same hash |
| 5 | **Asking, then buying.** A question to an owner, the answer recorded as the specification; a purchase of the smallest size that lasts | Panels 6 and 7 |
| 6 | **Tour and guide for act 1** | A newcomer can follow the tour without reading the code |
| 7 | **A job with a limit.** The customers' report, made by a program of its own; what it needs measured each night and forecast | Panel 8: left alone, it really runs out of memory, after the night the governor named |
| 8 | **Beside it, then instead of it.** Another version or size runs on the same nights, its report and its memory compared; the leaner one first, then the bigger | Panels 9 and 10, whichever way the reader answers |
| 9 | **Tour and guide for act 2** | A newcomer can follow both acts |

Slices 0 to 3 are worth showing alone: a shortage seen early and put right without spending anything.

## Questions

Each has a suggestion, and can wait for its slice.

1. **Data that must be deleted** (slice 2). Customer data often has a longest time as well as a shortest, whatever the space. *Left out of slice 2:* a limit that nothing acts on would look like a promise. When it is wanted, `retention` gains it in a later version of its schema. It is a legal duty, not a way to make room.
2. **How much room is enough** (slice 1). *Decided, 13 December 2026:* act when the disk will be full within 21 days, and aim to keep a tenth free. Both are in the governor's rules, where they can be changed.
3. **Who pays for a rebuild** (slice 3). Deleting copies is free until someone wants one back. *Suggested:* the proposal says what a rebuild takes, and nothing more for now.
4. **Rebuilt, but not the same** (slice 3). If a step has changed since, a rebuilt copy may differ. *Suggested:* compare its hash with the recorded one, and say when they differ.
5. **Nights that were missed** (slice 3). Once there is room again, the shops could send those nights' orders again. *Suggested:* leave it out unless the tour needs it, since the point is never to get there.
6. **Is memory the right second act?** (slice 7). One night's orders are small, so the job needs many more rows before its memory limit is real. *Measured, 13 December 2026:* yes, with a job that reads 90 days; no, with the nightly report. See "Act 2 in numbers".

## Out of scope

- A real cloud provider, real prices or real purchases.
- Growing and shrinking by the minute with traffic, as autoscalers do. This demo plans weeks ahead.
- Giving storage back when it is no longer needed. It is worth a later panel.
- Backups and disaster recovery. The tour says that a moved or deleted file here has no other copy.
- Legal advice on how long to keep anything. The periods are invented.

## Progress

| Slice | State |
|---|---|
| 0 | Built 13 December 2026: `capacity-demo-app/` (port 8400) and `capacity-demo-env/`, with `./capacity-demo run`, `until <night>`, `disk` and `down`. Five steps make the report from the demo's own catalogue, leaving three working copies a night; `Disk` is a folder that refuses a write that doesn't fit; each night is judged by the outcome's expectation (by 07:00). Left alone, the report arrives for 84 nights and fails on 24 December |
| 1 | Built 13 December 2026: `:measure` (`Measurement`, an append-only `MeasurementLog`, and `Forecast`, a straight line sloped by the latest measurements and drawn on from the last; tested on a water butt). The demo's `Governor` measures the disk after each night and reads its rules from `governor-rules.yaml` (act within 21 nights; a line through 14, and not before 7). It names the first night that won't fit, the outcome that stops, and what that rests on, and keeps what it said each night. `./capacity-demo forecast` draws it. It first warns after 3 December, and names 24 December on every one of the 21 nights from then. The sample orders are steady, so this shows the forecast working and is no test of it on uneven data; the jump in January is that |
| 2 | Built 13 December 2026: the root catalogue knows datasets (`pkg:dataset/<name>`: `about` with an owner, and `retention`), and `Retention` in `:delivery` says what an item's age allows: stay, move or delete (tested on a bakery's papers). The demo's catalogue describes three kinds of data, and `exports-old` has no entry. `./capacity-demo data` lists them, with what may be done. On 3 December that is 17.8 MB of working copies that may be deleted, no orders old enough to move, and one folder to ask about. Nothing is changed, and nothing has checked yet that the copies aren't in use |
| 3 | Built 13 December 2026. The root catalogue's outcomes may say what they read (`pkg:definition/outcome@1.5`, `reads`; `Reads` in `:delivery`), and a test holds the report's own runs to it. `Uses` finds what still uses an item: a run that may read it, a location showing it, kept data that would be made again from it, a person who reserved it. `Deletions` proposes only when the disk is running out; the data's owner approves; a proposal may shrink after it is shown and never grows; each item leaves a line first (what it was, its hash, who approved, what it can be made from); and the room made is measured against the room promised. The forecast takes room made off the nights before it, so a deletion doesn't look like a disk that is emptying, and leaves out nights the disk refused. `./capacity-demo approve`, `reserve`, `release`, `read`, `decisions`. Approved on 3 December, it frees 17.8 MB, moves the date from 24 December to 5 February, and the Christmas report arrives. A test makes a deleted night again from its orders and gets the same hash |
| 4 | Built 13 December 2026. A location may say what it is as storage (`pkg:definition/location@1.2`, `storage`: size, delay for each file, price; `Storage` in `:delivery`, tested on a bakery's attic), and the disk's size now comes from there. A move is four catalogued steps, `copy-item`, `check-copy`, `point-name` and `remove-original`, and the planner orders them from their contracts; copying requires an approval. `Store` finds an item by name wherever it is, so the report's steps and `read` don't know that anything moved. `Proposals` gives one proposal at a time, deletions first; whoever is in charge approves a move, and `undo` brings it back if it fits. Tests stop a move before each of the four steps, and spoil a copy: every time the item reads the same, and starting again finishes it. In the story, on 30 January, deleting leaves the disk full on 19 February, and moving 32 nights (3.3 MB, 3 pence a month) makes that 24 February. With every proposal approved on its night, a trial run to 31 May missed no report, with the disk at 38.3 MB. That takes one or two approvals every night from February, which is why approvals in advance came next. It also found a fault in the framework: a recipe made from a plan let a step run beside the check planned before it (`docs/history/planner-plan.md`) |
| 4, added | Approvals in advance, built 13 December 2026, before slice 5 because that part of the story asks for something every night. `Standing` keeps them (`standing.jsonl` until 22 December 2026, now the one decision log through the shared governor: delete or move, which data, who for, and what the specification said), and `Proposals.afterNight` carries out what they cover, through the same checks and into the same records, marked `standing`. The governor still acts on the plain line. What it tells a person counts the approvals in: a year is walked night by night, each night adding what the line says and losing what comes of age. While that keeps the disk clear for more than 21 nights, nobody is asked for anything new. `./capacity-demo approve <id> --always`, `ask-again <kind>`. Two yeses, on 3 December and 26 February, take the story to 31 May with every report delivered. With only the first, it names 19 March, three weeks ahead, and a test holds that to within three days of the night it fills |
| 5 | Built 13 December 2026. `Ahead` walks a year night by night, counting everything the specifications allow as it comes of age. If that leaves less than a tenth free within 21 nights (`keep-free` in the rules), there is no more to be had from the data, so `Proposals` asks about what nobody has described, and then proposes the smallest storage that lasts the year. The run now has its own copy of the catalogue, which takes changes from the governor: an answer becomes the data's entry, with who said so, and a purchase is a new size for the disk (`Storage` gained `step`, how much is sold at a time). Files whose names don't say how old they are count from the first night they were seen. Approvals in advance are now judged on the tenth too, so the second yes is asked for on 13 February, not 26 February. In the story it asks on 18 March. Kept for a year and quick, `exports-old` stays, 44.0 MB is needed, and 10 MB is bought: the disk peaks under 45 MB, and every report arrives to 30 September 2027. Not quick, it moves, and nothing is bought. `./capacity-demo answer exports-old`, and `approve buy-disk-of-50-mb` |
| 6 | Built 13 December 2026. `./capacity-demo tour` (`capacity-demo-env/scripts/tour.sh`) tells panels 1 to 7 in plain words from a fresh run, stopping at each proposal. The reader answers one real question, whether the old exports must be quick to read, and panel 7 follows: buy 10 MB, or move them and buy nothing. It ends with the three things the reader wanted, against what happened: 365 reports of 365, and a disk of 50 MB (or 40) where keeping everything would have taken 360.5 MB. `--no-pause` takes about 35 seconds once built, and `--quick no` takes the other ending. `docs/capacity-guide.md` does the same by hand, with captured output, and the README is now short. A test covers a question that nobody answers while the disk is about to fill: storage is offered all the same |
| 7 | Built 13 December 2026. `./capacity-demo start customer-spend` starts marketing's report; until then its outcome is private, and act 1 is exactly as it was (checked by capturing its guide again). The report's program is `capacity-demo-job`, plain Java, started by the app each night with a real limit (`-Xmx`) from the catalogue: `pkg:location/customer-spend-program`, `memory: { limit: 160000000 }`, an aspect this demo's catalogue adds itself. It measures what it holds at its fullest, and `Memory` keeps that each night and forecasts it by the same rules as the disk. Started after the night of 13 February 2027 and left alone, it holds 87.9 MB on its first night and about 1.2 to 1.4 MB more each night. The governor first warns after 8 March and names 29 March; less than a tenth is free from 30 March; the program really runs out on 12 April, and on every night after. The sales report doesn't share its memory, so it isn't harmed. The governor only warns so far: it had nothing to propose until slice 8 |
| 8 | Built 14 December 2026. When memory is short the governor proposes `try-leaner-program`. On your yes the report's version 1.1 (`CustomerSpendByRow`, one order at a time) goes to stage shadow, and the composer runs it beside the one in use. After seven nights with the same report it proposes `switch-to-leaner-program`. If you `decline`, or a trial goes wrong (a different report, none, or too little memory free), the governor stops the trial and offers `try-bigger-program`: version 1.2, the same program with more memory, the same trial, and its monthly cost (prices invented). Measured: the leaner one holds 4.2 MB against 125 MB, and every report matched. The bigger one was sized at 200 MB on 8 March and settled at 178 MB, with no more warnings to mid-June. The size comes from what it would read once all 90 nights are as busy as the last week, and the warning uses the same figure, since a straight line alone would have gone on rising and raised a false alarm. Once the program has run out there is no report to compare with, so the governor proposes the switch at once and says that nothing was compared. Not built: going back after a switch, and a smaller limit for the leaner one, which would save money |
| 9 | Built 14 December 2026. `./capacity-demo tour memory` (`scripts/tour-memory.sh`) tells act 2 in five panels, with the storage nights run quietly first. The reader answers one real question, whether to try the leaner program, and the ending follows (`--leaner yes|no`). The first tour offers it when it ends. `--no-pause` takes about two minutes. The guide has a second story with the same steps by hand. In both endings the customers' report arrived 107 times out of 107, and 12 April was an ordinary night |
