# The data pipeline demo

A second demo beside the pricing tour, built on the same framework (`amorphic-systems/`). The plan, its story
and its decisions are in [`docs/data-pipeline-demo-plan.md`](../docs/data-pipeline-demo-plan.md).

Four teams run a nightly pipeline, one after another, that turns a day's orders from the shops into a daily sales
report. Each team checks what it is handed before trusting it, and keeps its own staging copy so it can rerun its
part on its own. The report is right, but the orders are read eight times and staged three times. Slices 0 to 7
show the pipeline as it is today, which of its checks add nothing, and a cheaper plan the planner finds from the
contracts and costs, run as a graph with the orders and the customers side by side and three teams' steps fused
into one pass, with the quality facts each step measures carried with the data to the report, and the plan on
trial in shadow, delivering beside the teams' pipeline against the report's expectation, then published, fallen
back from and withdrawn on the governor's proposals; later slices add every team's approval and retiring the old
pipeline.

## Run it

You need Java 21 and `jq`. No Docker: the whole pipeline runs in one app.

```bash
./demo run
```

It builds and starts the app (port 8200; `APP_PORT` moves it), runs the report for the sample night, and shows
what each team's step did, and the quality facts the report carries:

```
Night 2026-12-10: the daily sales report, by the pipeline the teams run today
Recipe pkg:outcome/daily-sales-report@1.1, written by hand: each team's steps, the orders and the customers.

  team        step                        passes  copies  rows read  staged
  intake      intake                      1       1       2054       staging/intake/2026-12-10/orders.csv
  enrichment  enrichment-customers        0       -       400
  cleaning    cleaning-check              1       -       2054
  cleaning    cleaning-dedupe             1       1       2054       staging/cleaning/2026-12-10/orders.csv
  enrichment  enrichment-check            1       -       1994
  enrichment  enrichment-join             1       1       1994       staging/enrichment/2026-12-10/orders.csv
  reporting   reporting-check-fields      1       -       1994
  reporting   reporting-check-duplicates  1       -       1994
  reporting   reporting-sum               1       -       1994

The report, reports/daily-sales/2026-12-10/3cc277e1032b.csv:

  day         region      orders  sales
  2026-12-10  East        426     26523.05
  2026-12-10  North       385     23049.75
  2026-12-10  Scotland    410     25211.77
  2026-12-10  South West  422     25946.75
  2026-12-10  Wales       351     21593.86

What the report carries: what each step measured, on which data. Every fact travelled with the data.

  step                        condition     held  measured                                  on
  intake                      complete      yes   rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-check              complete      yes   rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-dedupe             deduplicated  yes   duplicates removed 60, rows checked 2054  staging/cleaning/2026-12-10/orders.csv
  enrichment-check            deduplicated  yes   rows checked 1994, rows rejected 0        staging/cleaning/2026-12-10/orders.csv
  reporting-check-fields      complete      yes   rows checked 1994, rows rejected 0        staging/enrichment/2026-12-10/orders.csv
  reporting-check-duplicates  deduplicated  yes   rows checked 1994, rows rejected 0        staging/enrichment/2026-12-10/orders.csv
  reporting-sum               complete      yes   orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10/3cc277e1032b.csv

Side by side: intake and enrichment-customers, since neither takes from the other.
8 passes, 3 copies.

Delivered to live as pkg:dataset/daily-sales-report?id=2026-12-10.1.
```

Leeds re-sent part of its file that night, so 60 orders arrived twice: Cleaning's dedupe removes them (2054 rows
in, 1994 out). Every other check finds nothing new: that is the waste the planner will name in slice 1.

## Which checks add nothing

Every team's step has a contract in the catalogue: what it needs and what it guarantees. A check passes the orders
through and guarantees something about them; a transform makes new data, holding only what it guarantees and what
it says it keeps (Enrichment's join keeps the orders complete and deduplicated). Read against those contracts, the
pipeline repeats itself:

```bash
./demo explain
```

```
  team        step                        kind
  intake      intake                      transform
  enrichment  enrichment-customers        transform
  cleaning    cleaning-check              check      adds nothing
  cleaning    cleaning-dedupe             transform
  enrichment  enrichment-check            check      adds nothing
  enrichment  enrichment-join             transform
  reporting   reporting-check-fields      check      adds nothing
  reporting   reporting-check-duplicates  check      adds nothing
  reporting   reporting-sum               transform

  Cleaning's cleaning-check ensures nothing new: intake.orders is already complete, made so by Intake's
    intake.
  Enrichment's enrichment-check ensures nothing new: cleaning-dedupe.orders is already deduplicated, made
    so by Cleaning's cleaning-dedupe.
  Reporting's reporting-check-fields ensures nothing new: enrichment-join.orders is already complete,
    made so by Intake's intake, and kept so by cleaning-dedupe and enrichment-join.
  Reporting's reporting-check-duplicates ensures nothing new: enrichment-join.orders is already
    deduplicated, made so by Cleaning's cleaning-dedupe, and kept so by enrichment-join.

4 of 9 steps add nothing: each checks what an earlier team already made true.
```

This is what the contracts claim, if every step keeps its word. Whether they do is for the evidence of runs to
show, in later slices.

## A plan nobody wrote

Each step's catalogue entry also says what one run of it costs: passes over the orders, and copies staged. The
planner reads the contracts and the costs, and plans the report, preferring fewer passes and, between equal passes,
fewer copies:

```bash
./demo plan
```

```
  The plan:
    team        step                         kind       passes  copies
    enrichment  enrichment-pick-customers    transform  0       0
    intake      intake-land-orders           transform  1       1
    3 teams     one pass:                    bundle     1       0
    cleaning      cleaning-dedupe            transform  -       -
    enrichment    enrichment-join-customers  transform  -       -
    reporting     reporting-sum-by-region    transform  -       -

  The recipe the teams run:
    team        step                        kind       passes  copies
    intake      intake                      transform  1       1
    enrichment  enrichment-customers        transform  0       0
    cleaning    cleaning-check              check      1       0
    cleaning    cleaning-dedupe             transform  1       1
    enrichment  enrichment-check            check      1       0
    enrichment  enrichment-join             transform  1       1
    reporting   reporting-check-fields      check      1       0
    reporting   reporting-check-duplicates  check      1       0
    reporting   reporting-sum               transform  1       0

  The plan as a graph: each step and what it takes from. Steps on one line run side by side.
    enrichment-pick-customers <- the night    intake-land-orders <- the night
    cleaning-dedupe <- intake-land-orders
    enrichment-join-customers <- cleaning-dedupe + enrichment-pick-customers
    reporting-sum-by-region <- enrichment-join-customers

  One pass: cleaning-dedupe, enrichment-join-customers and reporting-sum-by-region each work a row at a time,
  one after another in the app, so the planner fuses them: the orders are read once and nothing is staged
  between them. Nobody wrote the bundle; what it needs is what its parts need from outside it (customers, night
  and orders), and it gives the report.
  It is pkg:bundle/cleaning-dedupe-to-reporting-sum-by-region@1.0?hash=2cb30bee967ff6e59d416be41df0d104775ad8d8ce0db6dcf6e1d2564ddd70e9.

The planner's plan: 2 passes and 1 copy, in 5 steps, three of them in one pass. The recipe the teams run: 8 passes and 3 copies, in 9 steps.
A check only finds what's true of the data; the plan leaves them out, since each confirms what an earlier
step already makes so, and none can stand in for a step that makes it so without evidence that it passes.
```

A check only finds out what is true of the data: it passes the orders on or stops the run. So the planner never
lets a check stand in for a step that makes a fact true, unless the evidence of runs shows the check passes on
that data. Without that rule, Enrichment's duplicate check looks like a cheap way to deduplicated orders, and the
plan would stop on the first night with duplicates.

Every run records what each step did beside what the catalogue says it costs, so a catalogued cost that's wrong
shows up:

```bash
./demo run && ./demo run-plan && ./demo evidence
```

```
  recipe                              runs  catalogued          measured
  pkg:outcome/daily-sales-report@1.1  1     8 passes, 3 copies  8 passes, 3 copies
  the planner's plan                  1     2 passes, 1 copy    2 passes, 1 copy
```

`./demo run-plan` runs the planner's recipe (private to the planner, outcome 1.2) on the same steps: it delivers
the same report in 2 passes and 1 copy. A later slice runs it beside the teams' recipe as a shadow.

## Two branches, side by side

Enrichment's join used to read the customer list behind its contract's back. Join 2.0 takes it as an input, from
a step of Enrichment's own that picks the night's list, and 1.0 is withdrawn (catalogue changes 42 to 46). The
customers are now a branch of the pipeline beside the orders, and a recipe is a graph: each step takes from the
input or from earlier steps, and steps that don't take from each other run at the same time. `./demo plan` draws
the plan as a graph, and both `./demo run` and `./demo run-plan` say what ran side by side.

## One pass, three teams

Removing duplicates keeps the first of each order as it comes, the join adds each row's region, and the sum adds
each row to its region's total: each works a row at a time. Their catalogue entries say so (a `fusion` aspect,
added with a schema and a later version model, changes 47 to 51), with what each costs inside a pass. Where the
plan puts such steps one after another in the one app, the planner fuses them into a bundle, and the composer runs
it as one pass over the orders: the first part reads them, each row goes through all three in turn, and the sum
writes the report. Nothing is staged between them. Nobody wrote the bundle: its contract is derived from its
parts, and it has an address of its own. `./demo run-plan` shows it:

```
  team        step                       passes  copies  rows read  staged
  enrichment  enrichment-pick-customers  0       -       400
  intake      intake-land-orders         1       1       2054       staging/intake/2026-12-10/orders.csv
  cleaning    cleaning-dedupe            1       -       2054
  enrichment  enrichment-join-customers  0       -       1994
  reporting   reporting-sum-by-region    0       -       1994

The report, reports/daily-sales/2026-12-10/3cc277e1032b.csv:

  day         region      orders  sales
  2026-12-10  East        426     26523.05
  2026-12-10  North       385     23049.75
  2026-12-10  Scotland    410     25211.77
  2026-12-10  South West  422     25946.75
  2026-12-10  Wales       351     21593.86

What the report carries: what each step measured, on which data. Every fact travelled with the data.

  step                     condition     held  measured                                  on
  intake-land-orders       complete      yes   rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-dedupe          deduplicated  yes   duplicates removed 60, rows checked 2054  pass:cleaning/2026-12-10/orders
  reporting-sum-by-region  complete      yes   orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10/3cc277e1032b.csv

Side by side: enrichment-pick-customers and intake-land-orders, since neither takes from the other.
One pass: cleaning-dedupe, enrichment-join-customers and reporting-sum-by-region read the orders once,
staging nothing between them.
2 passes, 1 copy.
```

## Quality travels with the data

Each step checks at run time what it ensures, and says what it measured: rows checked and rows rejected, or
duplicates removed, on the dataset it measured. The fact goes in a `quality` aspect of its reply. The composer
stamps each fact with the step and the instance that measured it, sends each step the facts about the data it is
sent, and the outcome's reply carries them all: the report's facts, shown under it by `./demo run` above.

A check that fails says so too. On 2026-12-11 a till in Norwich left the amount off three orders
(`scripts/make-sample-data.py --till-fault`), and the run stops at Intake's check with the fact that failed:

```bash
./demo run 2026-12-11
```

```
Night 2026-12-11: the daily sales report, by the pipeline the teams run today
Recipe pkg:outcome/daily-sales-report@1.1, written by hand: each team's steps, the orders and the customers.

  team        step                  passes  copies  rows read  staged
  enrichment  enrichment-customers  0       -       400

The run stopped: step 'intake': 3 row(s) of norwich.csv fail the field check; the first, row 82: a field is missing

What the run carries: what each step measured, on which data, before it stopped.

  step    condition  held  measured                           on
  intake  complete   NO    rows checked 376, rows rejected 3  shops/2026-12-11/norwich.csv

Side by side: intake and enrichment-customers, since neither takes from the other.
0 passes, 0 copies.
```

The planner's plan has no checks of its own, so its report carries fewer facts, each measured by the step that
makes it so, one of them inside the pass (`./demo run-plan`):

```
  step                     condition     held  measured                                  on
  intake-land-orders       complete      yes   rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-dedupe          deduplicated  yes   duplicates removed 60, rows checked 2054  pass:cleaning/2026-12-10/orders
  reporting-sum-by-region  complete      yes   orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10/3cc277e1032b.csv
```

## Delivered, in live and shadow

The report is an outcome that lands somewhere: the catalogue names its location, `pkg:location/sales-report`,
with two environments, each a name that shows one report. The published recipe delivers to live, where the board
reads it; a recipe widened to shadow delivers to shadow, beside it. Each delivered report is an inventory item:
an id given when it lands (`pkg:dataset/daily-sales-report?id=2026-12-10.1`) and the hash of its bytes. The delivery
log, `.run/records/deliveries.jsonl`, records every one, and a name shows its latest. Reports are written under
their content's hash, so the same report is stored once, whoever made it.

What "done properly" means travels with the outcome, in its `expectation`: complete and deduplicated, chased at
06:00 if it isn't there, given up on at 07:00. Met, the night is delivered; breached, the owners are told and a
person decides. The recipe on trial carries the same expectation, plus a report matching live's 7 nights in a row.

`./demo week` puts the planner's recipe on trial (the planner adds it to the workshop, and `./demo shadow` widens
it to shadow by hand), then runs a week of nights. Nights are simulated: each night's run starts at 02:00 the
morning after.

```bash
./demo week
```

```
On trial: pkg:outcome/daily-sales-report@1.2, the planner's recipe
The planner added it to the workshop (pkg:catalogue/pipeline-workshop), private to the planner.
Widened to shadow by hand: from now on it runs beside the published recipe every night, on the same input, and
delivers its report to the shadow name of pkg:location/sales-report. Live is untouched.

Its expectation: the published one's (complete and deduplicated, chase at 06:00, give up at 07:00), plus a
report matching live's 7 nights in a row. Met, it counts towards promotion; breached, the owners are told and
it stops counting (hold).

A week of nights, each run at 02:00 the morning after (simulated)
Night 2026-12-04: live 2026-12-04.1 by daily-sales-report@1.1, shadow 2026-12-04.2 by daily-sales-report@1.2: the same report.
Night 2026-12-05: live 2026-12-05.1 by daily-sales-report@1.1, shadow 2026-12-05.2 by daily-sales-report@1.2: the same report.
Night 2026-12-06: live 2026-12-06.1 by daily-sales-report@1.1, shadow 2026-12-06.2 by daily-sales-report@1.2: the same report.
Night 2026-12-07: live 2026-12-07.1 by daily-sales-report@1.1, shadow 2026-12-07.2 by daily-sales-report@1.2: the same report.
Night 2026-12-08: live 2026-12-08.1 by daily-sales-report@1.1, shadow 2026-12-08.2 by daily-sales-report@1.2: the same report.
Night 2026-12-09: live 2026-12-09.1 by daily-sales-report@1.1, shadow 2026-12-09.2 by daily-sales-report@1.2: the same report.
Night 2026-12-10: live 2026-12-10.1 by daily-sales-report@1.1, shadow 2026-12-10.2 by daily-sales-report@1.2: the same report.

Deliveries to pkg:location/sales-report, as they stand at 2026-12-11 06:59

  night       live          landed  verdict  shadow        landed  verdict  same report  facts match
  2026-12-04  2026-12-04.1  02:00   met      2026-12-04.2  02:00   met      yes          yes
  2026-12-05  2026-12-05.1  02:00   met      2026-12-05.2  02:00   met      yes          yes
  2026-12-06  2026-12-06.1  02:00   met      2026-12-06.2  02:00   met      yes          yes
  2026-12-07  2026-12-07.1  02:00   met      2026-12-07.2  02:00   met      yes          yes
  2026-12-08  2026-12-08.1  02:00   met      2026-12-08.2  02:00   met      yes          yes
  2026-12-09  2026-12-09.1  02:00   met      2026-12-09.2  02:00   met      yes          yes
  2026-12-10  2026-12-10.1  02:00   met      2026-12-10.2  02:00   met      yes          yes

The recipe on trial, daily-sales-report@1.2, met its expectation 7 nights in a row, of 7 needed: its happy
path is promote, to propose publishing it.
The live name shows pkg:dataset/daily-sales-report?id=2026-12-10.1 (night 2026-12-10).
The shadow name shows pkg:dataset/daily-sales-report?id=2026-12-10.2 (night 2026-12-10).
```

Same hash, same report: only a mismatch would be compared row by row. The quality facts match as far as the
expectation asks: both reports are complete and deduplicated, though the trial's recipe has fewer steps saying so.

Then a late night: the trial's run is held back until 07:15 on 2026-12-12. At 06:30 nothing has come, and the
absence is a state of its own: the owners are told. At 07:15 it lands, after the give-up time: a breach, and the
unhappy path. The live report is untouched: live shows the teams' report for the night.

```bash
./demo night 2026-12-12 --shadow-late
./demo deliveries --at 2026-12-13T06:30:00Z
./demo deliveries
```

```
Night 2026-12-12: live 2026-12-12.1 by daily-sales-report@1.1, shadow 2026-12-12.2 by daily-sales-report@1.2, its run started late, at 07:15: the same report.

Deliveries to pkg:location/sales-report, as they stand at 2026-12-13 06:30

  night       live          landed  verdict  shadow        landed  verdict  same report  facts match
  2026-12-04  2026-12-04.1  02:00   met      2026-12-04.2  02:00   met      yes          yes
  2026-12-05  2026-12-05.1  02:00   met      2026-12-05.2  02:00   met      yes          yes
  2026-12-06  2026-12-06.1  02:00   met      2026-12-06.2  02:00   met      yes          yes
  2026-12-07  2026-12-07.1  02:00   met      2026-12-07.2  02:00   met      yes          yes
  2026-12-08  2026-12-08.1  02:00   met      2026-12-08.2  02:00   met      yes          yes
  2026-12-09  2026-12-09.1  02:00   met      2026-12-09.2  02:00   met      yes          yes
  2026-12-10  2026-12-10.1  02:00   met      2026-12-10.2  02:00   met      yes          yes
  2026-12-12  2026-12-12.1  02:00   met      -             -       chasing  -            -

2026-12-12, shadow: chasing, nothing by the chase at 06:00; the owners are told.

The recipe on trial, daily-sales-report@1.2, met its expectation 7 nights in a row, of 7 needed: its happy
path is promote, to propose publishing it.
The live name shows pkg:dataset/daily-sales-report?id=2026-12-12.1 (night 2026-12-12).

Deliveries to pkg:location/sales-report, as they stand at 2026-12-13 07:15

  night       live          landed  verdict  shadow        landed  verdict   same report  facts match
  2026-12-04  2026-12-04.1  02:00   met      2026-12-04.2  02:00   met       yes          yes
  2026-12-05  2026-12-05.1  02:00   met      2026-12-05.2  02:00   met       yes          yes
  2026-12-06  2026-12-06.1  02:00   met      2026-12-06.2  02:00   met       yes          yes
  2026-12-07  2026-12-07.1  02:00   met      2026-12-07.2  02:00   met       yes          yes
  2026-12-08  2026-12-08.1  02:00   met      2026-12-08.2  02:00   met       yes          yes
  2026-12-09  2026-12-09.1  02:00   met      2026-12-09.2  02:00   met       yes          yes
  2026-12-10  2026-12-10.1  02:00   met      2026-12-10.2  02:00   met       yes          yes
  2026-12-12  2026-12-12.1  02:00   met      2026-12-12.2  07:15   breached  yes          yes

2026-12-12, shadow: breached, arrived at 07:15, after 07:00. Unhappy path: tell-owners, hold.

The recipe on trial, daily-sales-report@1.2, met its expectation 0 nights in a row, of 7 needed.
The live name shows pkg:dataset/daily-sales-report?id=2026-12-12.1 (night 2026-12-12).
The shadow name shows pkg:dataset/daily-sales-report?id=2026-12-12.2 (night 2026-12-12).
```

## Promote, withdraw, fall back

From a fresh start (`./demo down`), after `./demo week` the recipe on trial has met its expectation seven nights in a
row. `./demo inventory` reads the delivery log and the catalogues: what each name holds, and each recipe's part.

```bash
./demo inventory
```

```
What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2026-12-10.1  3cc277e1032b  daily-sales-report@1.1  02:00   2026-12-10, met  complete held (4 facts), deduplicated held (3 facts)
  shadow  2026-12-10.2  3cc277e1032b  daily-sales-report@1.2  02:00   2026-12-10, met  complete held (2 facts), deduplicated held (1 fact)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline           everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline           serving, delivers to live
  daily-sales-report@1.2  pkg:catalogue/pipeline-workshop  on trial, delivers to shadow
```

Its happy path is `promote`, so the governor proposes publishing it, with the evidence and the changes approving it
makes. Publishing changes the catalogue and moves the names: live shows the report the trial already delivered,
the one the evidence is about, and the teams' recipe swaps into shadow as the fallback. Nothing is rebuilt.

```bash
./demo propose
./demo approve publish-1.2
./demo inventory
```

```
Proposal publish-1.2: publish daily-sales-report@1.2
Its happy path: promote. Publishing makes the live name show the report it already delivered.

Evidence:
  - met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed
  - each night the same report as live's, by hash, and the quality facts matching
  - on 2026-12-10 it delivered pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b

Approving it changes the catalogue:
  - pkg:catalogue/pipeline: daily-sales-report@1.2, about and expectation and plan and recipe and visibility:
Published: met its expectation 7 nights in a row in shadow.
  - pkg:catalogue/pipeline: daily-sales-report@1.1, visibility: Kept in shadow as the fallback for 1.2.

and moves the names, rebuilding nothing:
  - live shows 2026-12-10.2 (was 2026-12-10.1)
  - shadow shows 2026-12-10.1 (was 2026-12-10.2)

Approve with: ./demo approve publish-1.2
Approved
2026-12-11 07:41:47 you: publish daily-sales-report@1.2. Its happy path: promote. Publishing makes the live
name show the report it already delivered.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-10 it delivered
pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b.
  Changed: pkg:catalogue/pipeline change 54: pkg:outcome/daily-sales-report@1.2, about and recipe and plan
and visibility and expectation
  Changed: pkg:catalogue/pipeline change 55: pkg:outcome/daily-sales-report@1.1, visibility
  Moved: live now shows 2026-12-10.2 (was 2026-12-10.1)
  Moved: shadow now shows 2026-12-10.1 (was 2026-12-10.2)
  Rebuilt: nothing: the names show reports already made.

What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2026-12-10.2  3cc277e1032b  daily-sales-report@1.2  02:00   2026-12-10, met  complete held (2 facts), deduplicated held (1 fact)
  shadow  2026-12-10.1  3cc277e1032b  daily-sales-report@1.1  02:00   2026-12-10, met  complete held (4 facts), deduplicated held (3 facts)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  the fallback, delivers to shadow
  daily-sales-report@1.2  pkg:catalogue/pipeline  serving, delivers to live
```

The next night the bundle serves, in 2 passes and 1 copy, and the teams' recipe still runs beside it, compared.
Falling back is the same change in reverse: allowed at once, without a proposal, and recorded with who did it and
why. The live name shows the teams' report for the night straight away, and the bundle goes back on trial, to
earn its way in again.

```bash
./demo night 2026-12-12
./demo fallback "A board member questioned a figure"
```

```
Night 2026-12-12: live 2026-12-12.1 by daily-sales-report@1.2, shadow 2026-12-12.2 by daily-sales-report@1.1: the same report.
Fallen back
2026-12-11 07:41:47 you: fall-back daily-sales-report@1.2. A board member questioned a figure.
  Evidence: the live name showed pkg:dataset/daily-sales-report?id=2026-12-12.1.
  Changed: pkg:catalogue/pipeline change 56: pkg:outcome/daily-sales-report@1.1, visibility
  Changed: pkg:catalogue/pipeline change 57: pkg:outcome/daily-sales-report@1.2, visibility and expectation
  Moved: live now shows 2026-12-12.2 (was 2026-12-12.1)
  Moved: shadow now shows 2026-12-12.1 (was 2026-12-12.2)
  Rebuilt: nothing: the names show reports already made.
```

Then a forced failure: `--fault-in-pass` makes the fused pass lose its last order. The sum ending the pass counts
what it summed against what it read, so the bundle's report says it isn't complete, and it differs from live's.
Its own report was wrong, so the governor proposes withdrawing it, with the evidence as its reason (decision 22). A
late night would only have held it.

```bash
./demo night 2026-12-13 --fault-in-pass
./demo propose
./demo approve withdraw-1.2
./demo inventory
```

```
Night 2026-12-13: live 2026-12-13.1 by daily-sales-report@1.1, shadow 2026-12-13.2 by daily-sales-report@1.2: a different report.
Proposal withdraw-1.2: withdraw daily-sales-report@1.2
Its own report was wrong, so it is withdrawn with the evidence as its reason; the planner won't offer the
same plan again (decision 22).

Evidence:
  - 2026-12-13: complete failed on reports/daily-sales/2026-12-13/17aebe235431.csv, found by
reporting-sum-by-region
  - 2026-12-13: live delivered pkg:dataset/daily-sales-report?id=2026-12-13.1, the trial
pkg:dataset/daily-sales-report?id=2026-12-13.2, 2 rows differing

Approving it changes the catalogue:
  - pkg:catalogue/pipeline-workshop: daily-sales-report@1.2, lifecycle: Withdrawn: On 2026-12-13: complete
failed on reports/daily-sales/2026-12-13/17aebe235431.csv, found by reporting-sum-by-region.
  - pkg:catalogue/pipeline: daily-sales-report@1.2, lifecycle: Withdrawn: On 2026-12-13: complete failed on
reports/daily-sales/2026-12-13/17aebe235431.csv, found by reporting-sum-by-region.

Approve with: ./demo approve withdraw-1.2
Approved
2026-12-11 07:41:48 you: withdraw daily-sales-report@1.2. Its own report was wrong, so it is withdrawn with
the evidence as its reason; the planner won't offer the same plan again (decision 22).
  Evidence: 2026-12-13: complete failed on reports/daily-sales/2026-12-13/17aebe235431.csv, found by
reporting-sum-by-region; 2026-12-13: live delivered pkg:dataset/daily-sales-report?id=2026-12-13.1, the trial
pkg:dataset/daily-sales-report?id=2026-12-13.2, 2 rows differing.
  Changed: pkg:catalogue/pipeline-workshop change 4: pkg:outcome/daily-sales-report@1.2, lifecycle
  Changed: pkg:catalogue/pipeline change 58: pkg:outcome/daily-sales-report@1.2, lifecycle
  Rebuilt: nothing.

What pkg:location/sales-report holds

  name  shows         hash          made by                 landed  night            quality
  live  2026-12-13.1  eb88ab15ecdf  daily-sales-report@1.1  02:00   2026-12-13, met  complete held (4 facts), deduplicated held (3 facts)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  serving, delivers to live
  daily-sales-report@1.2  pkg:catalogue/pipeline  withdrawn

daily-sales-report@1.2 was withdrawn: On 2026-12-13: complete failed on
reports/daily-sales/2026-12-13/17aebe235431.csv, found by reporting-sum-by-region.
```

`./demo decisions` lists every decision, each with its evidence, the catalogue changes it made and the names it
moved.

`./demo runs` lists every run since the app started; `./demo down` stops it and removes what it wrote.

## What is here

| | |
|---|---|
| `catalogue.yaml` | The demo's catalogue, a log of changes: an `owner` aspect added with no new code (a schema and a later capability model), every team's step with its owner, contract and cost (a `cost` aspect added the same way), and the report's recipe as the teams run it; the report's location and its expectation (slice 6) |
| `problems.yaml` | What the report starts from and must reach, in the terms of the contracts, and which costs matter, in order |
| `schemas/` | The schemas the catalogue names |
| `data/` | The shops' files for a week of nights (2026-12-04 to 2026-12-10), a night with a till fault (2026-12-11), spare nights (2026-12-12 and 13), and the customers. Made by `scripts/make-sample-data.py <night>...` (`--till-fault` before a night), deterministic, committed |
| `demo` | Starts the app, runs nights by the teams' recipe or the plan, explains the recipe, plans the report (with the steps it fuses into one pass), shows the evidence, puts the plan on trial in shadow and shows each night's deliveries |
| `.run/` | What a running demo writes: the store (staging copies and reports), `records/runs.jsonl` (one line per run, with each step's passes and copies), `records/topology.jsonl`, `records/deliveries.jsonl` (one line per delivered report) and `records/workshop.yaml` (the workshop, where the planner's recipe goes on trial), a copy of `catalogue.yaml` and `schemas/` the governor appends to, and `records/decisions.jsonl`. Removed by `./demo down` |

The app is `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`). It depends on the framework only; the
build fails if it depends on the pricing demo, or the pricing demo on it (`checkFrameworkDependencies`).
