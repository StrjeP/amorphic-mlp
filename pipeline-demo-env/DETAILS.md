# The data pipeline demo in detail

**You don't need this page to follow the demo.** It is the reference: what each part added, in the order it was built, with
output from real runs. New here? Read the [short page](README.md) and run the tour.

A second demo beside the pricing tour, built on the same framework (`amorphic-systems/`). The plan, its story
and its decisions are in [`docs/history/data-pipeline-demo-plan.md`](../docs/history/data-pipeline-demo-plan.md).

Four teams run a nightly pipeline, one after another, that turns a day's orders from the shops into a daily sales
report. Each team checks what it is handed before trusting it, and keeps its own staging copy so it can rerun its
part on its own. The report is right, but the orders are read eight times and staged three times. Slices 0 to 9
show the pipeline as it is today, which of its checks add nothing, and a cheaper plan the planner finds from the
contracts and costs, run as a graph with the orders and the customers side by side and three teams' steps fused
into one pass, with the quality facts each step measures carried with the data to the report, and the plan on
trial in shadow, delivering beside the teams' pipeline against the report's expectation, then published once
every team agrees and one more night passes, fallen back from and withdrawn, and the old pipeline held as a
fallback per cycle until it and the staging nothing writes are retired; then a fix that is meant to change the
figures declares where, is checked against what it declares, and corrects the past nights by moving names.

To see it all in five minutes, in plain words, run `./demo tour` (Enter approves each proposal; `--no-pause` runs
straight through). To walk through it by hand, follow the [step-by-step guide](../docs/pipeline-guide.md). Each
section below shows what a slice (a piece of the building work) added.

**Act 2, "Work you don't run"**, is `./demo tour partners` (about eight minutes; it also needs
[uv](https://docs.astral.sh/uv/)). The shops sell books, and what they expect rests on suppliers, a wholesaler and
an accountant. Its [step-by-step guide](../docs/partners-guide.md) starts from a fresh run, with no need of act 1,
and [an article](../docs/articles/work-you-dont-run.md) says what it shows.

**Act 3, "One late file"**, is `./demo tour network` (about four minutes). One shop's file is late, and each pipeline
that rests on it works out what that means for itself. Its [step-by-step guide](../docs/network-guide.md) starts from a
fresh run, and [an article](../docs/articles/one-late-file.md) says what it shows.

## Run it

You need Java 21, `jq` and `python3`. No Docker: the whole pipeline runs in one app.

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

## Every team agrees, and the name moves

From a fresh start (`./demo down`), after `./demo week` the recipe on trial has met its expectation seven nights in
a row. `./demo inventory` reads the delivery log and the catalogues: what each name holds, each recipe's part, and
the teams' staging locations.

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

The teams' staging:

  staging-intake      intake      staged by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    staged by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  staged by 1.1's enrichment-join
```

Its happy path is `promote`, so the governor proposes publishing it. It replaces the recipe whose steps four teams
own, so it waits for all four (decision 15), and names each team's steps.

```bash
./demo propose
```

```
Proposal publish-1.2: publish daily-sales-report@1.2
Its happy path: promote. It replaces the steps of every team below, so each team approves; then it waits for
one more night that meets its expectation. Publishing makes the live name show the report it already
delivered.

Evidence:
  - met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed
  - each night the same report as live's, by hash, and the quality facts matching
  - on 2026-12-10 it delivered pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b, carrying
complete held (2 facts), deduplicated held (1 fact)

Owners:
  - intake, for intake: to approve
  - cleaning, for cleaning-check, cleaning-dedupe: to approve
  - enrichment, for enrichment-customers, enrichment-check, enrichment-join: to approve
  - reporting, for reporting-check-fields, reporting-check-duplicates, reporting-sum: to approve

Waiting for intake, cleaning, enrichment and reporting to approve.

When it is made, it changes the catalogue:
  - pkg:catalogue/pipeline: daily-sales-report@1.2, about and expectation and plan and recipe and visibility:
Published: met its expectation in shadow, approved by every owner, and the night after too.
  - pkg:catalogue/pipeline: daily-sales-report@1.1, visibility: Kept in shadow as the fallback for 1.2.

and moves the names, rebuilding nothing:
  - live shows 2026-12-10.2 (was 2026-12-10.1)
  - shadow shows 2026-12-10.1 (was 2026-12-10.2)

Approve with: ./demo approve publish-1.2 (as each owner in turn), or --as <owner>
```

`./demo approve` asks each team in turn (`--as <owner>` approves as one). Each approval is recorded with the evidence
that team saw, the same for all four: the nights matched and the quality facts on the last one. The last approval
starts a wait of one night (decision 26).

```bash
./demo approve publish-1.2
```

```
Approving publish-1.2

2026-12-11 08:15:27 intake: approval publish-1.2. Approved as intake, the owner of intake. Still to approve:
cleaning, enrichment and reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-10 it delivered
pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b, carrying complete held (2 facts),
deduplicated held (1 fact).

2026-12-11 08:15:27 cleaning: approval publish-1.2. Approved as cleaning, the owner of cleaning-check and
cleaning-dedupe. Still to approve: enrichment and reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-10 it delivered
pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b, carrying complete held (2 facts),
deduplicated held (1 fact).

2026-12-11 08:15:27 enrichment: approval publish-1.2. Approved as enrichment, the owner of
enrichment-customers, enrichment-check and enrichment-join. Still to approve: reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-10 it delivered
pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b, carrying complete held (2 facts),
deduplicated held (1 fact).

2026-12-11 08:15:27 reporting: approval publish-1.2. Approved as reporting, the owner of
reporting-check-fields, reporting-check-duplicates and reporting-sum. Every owner has approved: it publishes
after the next night's run, if that run meets its expectation (decision 26).
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-10 it delivered
pkg:dataset/daily-sales-report?id=2026-12-10.2, hash 3cc277e1032b, carrying complete held (2 facts),
deduplicated held (1 fact).
```

The next night's run meets its expectation, so the governor publishes it: the live name moves to the report the
bundle already delivered that night, the teams' recipe swaps into shadow as the fallback, and nothing is rebuilt.

```bash
./demo night 2026-12-12
./demo inventory
```

```
Night 2026-12-12: live 2026-12-12.1 by daily-sales-report@1.1, shadow 2026-12-12.2 by daily-sales-report@1.2: the same report.
  2026-12-11 08:15:27 governor: publish daily-sales-report@1.2. Approved by all four owners, and 2026-12-12's
  run met its expectation, ending the wait.
    Evidence: approved by intake, cleaning, enrichment and reporting on the evidence up to 2026-12-10; on
  2026-12-12, the night after the last approval, it delivered pkg:dataset/daily-sales-report?id=2026-12-12.2:
  the same report as live's, the quality facts matching.
    Changed: pkg:catalogue/pipeline change 58: pkg:outcome/daily-sales-report@1.2, about and recipe and plan
  and visibility and expectation
    Changed: pkg:catalogue/pipeline change 59: pkg:outcome/daily-sales-report@1.1, visibility
    Moved: live now shows 2026-12-12.2 (was 2026-12-12.1)
    Moved: shadow now shows 2026-12-12.1 (was 2026-12-12.2)
    Rebuilt: nothing: the names show reports already made.

What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2026-12-12.2  6a5e3a726963  daily-sales-report@1.2  02:00   2026-12-12, met  complete held (2 facts), deduplicated held (1 fact)
  shadow  2026-12-12.1  6a5e3a726963  daily-sales-report@1.1  02:00   2026-12-12, met  complete held (4 facts), deduplicated held (3 facts)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  the fallback, delivers to shadow
  daily-sales-report@1.2  pkg:catalogue/pipeline  serving, delivers to live

The fallback, daily-sales-report@1.1, held per cycle since 2026-12-12:

  cycle        runs  clean in a row  needed  ceiling  held
  daily        0     0               7       30       yes
  weekly       0     0               2       8        yes
  month-end    0     0               1       4        yes
  quarter-end  0     0               1       2        yes

The teams' staging:

  staging-intake      intake      staged by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    staged by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  staged by 1.1's enrichment-join
```

## Falling back, and a withdrawal

Falling back is the publishing change in reverse: allowed at once, without a proposal, and recorded with who did it
and why. The live name shows the teams' report for the night straight away, and the bundle goes back on trial, to
earn its way in again.

```bash
./demo night 2026-12-13
./demo fallback "A board member questioned a figure"
```

```
Night 2026-12-13: live 2026-12-13.1 by daily-sales-report@1.2, shadow 2026-12-13.2 by daily-sales-report@1.1: the same report.
Fallen back
2026-12-11 08:15:28 you: fall-back daily-sales-report@1.2. A board member questioned a figure.
  Evidence: the live name showed pkg:dataset/daily-sales-report?id=2026-12-13.1.
  Changed: pkg:catalogue/pipeline change 60: pkg:outcome/daily-sales-report@1.1, visibility
  Changed: pkg:catalogue/pipeline change 61: pkg:outcome/daily-sales-report@1.2, visibility and expectation
  Moved: live now shows 2026-12-13.2 (was 2026-12-13.1)
  Moved: shadow now shows 2026-12-13.1 (was 2026-12-13.2)
  Rebuilt: nothing: the names show reports already made.
```

Then a forced failure: `--fault-in-pass` makes the fused pass lose its last order. The sum ending the pass counts
what it summed against what it read, so the bundle's report says it isn't complete, and it differs from live's.
Its own report was wrong, so the governor proposes withdrawing it, with the evidence as its reason (decision 22).
Any one person may approve a withdrawal. A late night would only have held it.

```bash
./demo night 2026-12-14 --fault-in-pass
./demo propose
./demo approve withdraw-1.2
./demo inventory
```

```
Night 2026-12-14: live 2026-12-14.1 by daily-sales-report@1.1, shadow 2026-12-14.2 by daily-sales-report@1.2: a different report.
Proposal withdraw-1.2: withdraw daily-sales-report@1.2
Its own report was wrong, so it is withdrawn with the evidence as its reason; the planner won't offer the
same plan again (decision 22).

Evidence:
  - 2026-12-14: complete failed on reports/daily-sales/2026-12-14/d48c0ae03620.csv, found by
reporting-sum-by-region
  - 2026-12-14: live delivered pkg:dataset/daily-sales-report?id=2026-12-14.1, the trial
pkg:dataset/daily-sales-report?id=2026-12-14.2, 2 rows differing

Any one person approves: withdrawing protects the report.

When it is made, it changes the catalogue:
  - pkg:catalogue/pipeline-workshop: daily-sales-report@1.2, lifecycle: Withdrawn: On 2026-12-14: complete
failed on reports/daily-sales/2026-12-14/d48c0ae03620.csv, found by reporting-sum-by-region.
  - pkg:catalogue/pipeline: daily-sales-report@1.2, lifecycle: Withdrawn: On 2026-12-14: complete failed on
reports/daily-sales/2026-12-14/d48c0ae03620.csv, found by reporting-sum-by-region.

Approve with: ./demo approve withdraw-1.2
Approving withdraw-1.2

2026-12-11 08:15:28 you: withdraw daily-sales-report@1.2. Its own report was wrong, so it is withdrawn with
the evidence as its reason; the planner won't offer the same plan again (decision 22).
  Evidence: 2026-12-14: complete failed on reports/daily-sales/2026-12-14/d48c0ae03620.csv, found by
reporting-sum-by-region; 2026-12-14: live delivered pkg:dataset/daily-sales-report?id=2026-12-14.1, the trial
pkg:dataset/daily-sales-report?id=2026-12-14.2, 2 rows differing.
  Changed: pkg:catalogue/pipeline-workshop change 4: pkg:outcome/daily-sales-report@1.2, lifecycle
  Changed: pkg:catalogue/pipeline change 62: pkg:outcome/daily-sales-report@1.2, lifecycle
  Rebuilt: nothing.

What pkg:location/sales-report holds

  name  shows         hash          made by                 landed  night            quality
  live  2026-12-14.1  39859d34baa8  daily-sales-report@1.1  02:00   2026-12-14, met  complete held (4 facts), deduplicated held (3 facts)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  serving, delivers to live
  daily-sales-report@1.2  pkg:catalogue/pipeline  withdrawn

daily-sales-report@1.2 was withdrawn: On 2026-12-14: complete failed on
reports/daily-sales/2026-12-14/d48c0ae03620.csv, found by reporting-sum-by-region.

The teams' staging:

  staging-intake      intake      staged by 1.1's intake
  staging-cleaning    cleaning    staged by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  staged by 1.1's enrichment-join
```

## The fallback held per cycle, then retired

From a fresh start again, after the week and the four approvals, any team may withdraw its approval during the
wait, with its cause. The wait stops; the team approves again when it is ready, and the next night ends the wait.

```bash
./demo withdraw-approval publish-1.2 --as cleaning "We want to see the 12th's input first"
./demo night 2026-12-12
./demo approve publish-1.2 --as cleaning
./demo night 2026-12-13
```

```
2026-12-11 08:15:34 cleaning: approval-withdrawn publish-1.2. Withdrew cleaning's approval. We want to see
the 12th's input first. The wait stops.
  Evidence: approved at 2026-12-11 08:15, on the evidence up to 2026-12-10.
Night 2026-12-12: live 2026-12-12.1 by daily-sales-report@1.1, shadow 2026-12-12.2 by daily-sales-report@1.2: the same report.
Approving publish-1.2

2026-12-11 08:15:35 cleaning: approval publish-1.2. Approved as cleaning, the owner of cleaning-check and
cleaning-dedupe. Every owner has approved: it publishes after the next night's run, if that run meets its
expectation (decision 26).
  Evidence: met its expectation 8 nights in a row, 2026-12-04 to 2026-12-12, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-12 it delivered
pkg:dataset/daily-sales-report?id=2026-12-12.2, hash 6a5e3a726963, carrying complete held (2 facts),
deduplicated held (1 fact).
Night 2026-12-13: live 2026-12-13.1 by daily-sales-report@1.1, shadow 2026-12-13.2 by daily-sales-report@1.2: the same report.
  2026-12-11 08:15:35 governor: publish daily-sales-report@1.2. Approved by all four owners, and 2026-12-13's
  run met its expectation, ending the wait.
    Evidence: approved by intake, enrichment and reporting on the evidence up to 2026-12-10 and cleaning on the
  evidence up to 2026-12-12; on 2026-12-13, the night after the last approval, it delivered
  pkg:dataset/daily-sales-report?id=2026-12-13.2: the same report as live's, the quality facts matching.
    Changed: pkg:catalogue/pipeline change 58: pkg:outcome/daily-sales-report@1.2, about and recipe and plan
  and visibility and expectation
    Changed: pkg:catalogue/pipeline change 59: pkg:outcome/daily-sales-report@1.1, visibility
    Moved: live now shows 2026-12-13.2 (was 2026-12-13.1)
    Moved: shadow now shows 2026-12-13.1 (was 2026-12-13.2)
    Rebuilt: nothing: the names show reports already made.
```

Once published, the teams' recipe is held as the fallback per cycle (decision 21), as its expectation in the
catalogue says: seven clean nights let the ordinary nights go, two clean Sundays the week ends, and the year end
is both a month end and a quarter end (shortened for the demo). A clean night is the bundle delivering on time,
meeting its expectation and matching the fallback's report. On a night no cycle still needs it, the fallback
doesn't run.

```bash
./demo nights 2026-12-14 2026-12-31
./demo inventory
```

```
Night 2026-12-14: live 2026-12-14.1 by daily-sales-report@1.2, shadow 2026-12-14.2 by daily-sales-report@1.1: the same report.
Night 2026-12-15: live 2026-12-15.1 by daily-sales-report@1.2, shadow 2026-12-15.2 by daily-sales-report@1.1: the same report.
Night 2026-12-16: live 2026-12-16.1 by daily-sales-report@1.2, shadow 2026-12-16.2 by daily-sales-report@1.1: the same report.
Night 2026-12-17: live 2026-12-17.1 by daily-sales-report@1.2, shadow 2026-12-17.2 by daily-sales-report@1.1: the same report.
Night 2026-12-18: live 2026-12-18.1 by daily-sales-report@1.2, shadow 2026-12-18.2 by daily-sales-report@1.1: the same report.
Night 2026-12-19: live 2026-12-19.1 by daily-sales-report@1.2, shadow 2026-12-19.2 by daily-sales-report@1.1: the same report.
Night 2026-12-20: live 2026-12-20.1 by daily-sales-report@1.2, shadow 2026-12-20.2 by daily-sales-report@1.1: the same report.
Night 2026-12-21: live 2026-12-21.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-22: live 2026-12-22.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-23: live 2026-12-23.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-24: live 2026-12-24.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-25: live 2026-12-25.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-26: live 2026-12-26.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-27: live 2026-12-27.1 by daily-sales-report@1.2, shadow 2026-12-27.2 by daily-sales-report@1.1: the same report.
Night 2026-12-28: live 2026-12-28.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-29: live 2026-12-29.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-30: live 2026-12-30.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't held on this night.
Night 2026-12-31: live 2026-12-31.1 by daily-sales-report@1.2, shadow 2026-12-31.2 by daily-sales-report@1.1: the same report.

What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2026-12-31.1  d276769bbf67  daily-sales-report@1.2  02:00   2026-12-31, met  complete held (2 facts), deduplicated held (1 fact)
  shadow  2026-12-31.2  d276769bbf67  daily-sales-report@1.1  02:00   2026-12-31, met  complete held (4 facts), deduplicated held (3 facts)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  the fallback, delivers to shadow
  daily-sales-report@1.2  pkg:catalogue/pipeline  serving, delivers to live

The fallback, daily-sales-report@1.1, held per cycle since 2026-12-13:

  cycle        runs  clean in a row  needed  ceiling  held
  daily        18    18              7       30       let go on 2026-12-20
  weekly       2     2               2       8        let go on 2026-12-27
  month-end    1     1               1       4        let go on 2026-12-31
  quarter-end  1     1               1       2        let go on 2026-12-31

The teams' staging:

  staging-intake      intake      staged by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    staged by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  staged by 1.1's enrichment-join
```

Every cycle has been proved, so the governor proposes retiring the teams' recipe, to the four teams whose steps it
runs. Once it is retired, nothing still running writes Cleaning's or Enrichment's staging any more: the bundle does
their work inside one pass. Each is proposed for retirement to its owner. Intake's staging stays: the bundle reads
it.

```bash
./demo propose
./demo approve retire-1.1
./demo propose
./demo approve retire-staging-cleaning
./demo approve retire-staging-enrichment
./demo inventory
./demo decisions --short
```

```
Proposal retire-1.1: retire daily-sales-report@1.1
Its fallback period has ended: every cycle the report has was proved without it, so it stops running beside
1.2. Its reports stay in the delivery log.

Evidence:
  - 1.2 has served since 2026-12-13
  - daily: let go on 2026-12-20, after 7 clean nights in a row
  - weekly: let go on 2026-12-27, after 2 clean week ends in a row
  - month-end: let go on 2026-12-31, after a clean month end
  - quarter-end: let go on 2026-12-31, after a clean quarter end

Owners:
  - intake, for intake: to approve
  - cleaning, for cleaning-check, cleaning-dedupe: to approve
  - enrichment, for enrichment-customers, enrichment-check, enrichment-join: to approve
  - reporting, for reporting-check-fields, reporting-check-duplicates, reporting-sum: to approve

Waiting for intake, cleaning, enrichment and reporting to approve.

When it is made, it changes the catalogue:
  - pkg:catalogue/pipeline: daily-sales-report@1.1, lifecycle: Retired: its fallback period ended on
2026-12-31, every cycle proved without it.

Approve with: ./demo approve retire-1.1 (as each owner in turn), or --as <owner>
Approving retire-1.1

(the four approvals, as above, then:)

2026-12-11 08:15:37 governor: retire daily-sales-report@1.1. Its fallback period has ended: every cycle the
report has was proved without it, so it stops running beside 1.2. Its reports stay in the delivery log.
  Evidence: 1.2 has served since 2026-12-13; daily: let go on 2026-12-20, after 7 clean nights in a row;
weekly: let go on 2026-12-27, after 2 clean week ends in a row; month-end: let go on 2026-12-31, after a
clean month end; quarter-end: let go on 2026-12-31, after a clean quarter end.
  Changed: pkg:catalogue/pipeline change 60: pkg:outcome/daily-sales-report@1.1, lifecycle
  Rebuilt: nothing.
Proposal retire-staging-cleaning: retire staging-cleaning
Nothing still running writes or reads the staging copies cleaning made, so the location is retired.

Evidence:
  - no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now, staging
nothing

Owners:
  - cleaning, for staging-cleaning: to approve

Waiting for cleaning to approve.

When it is made, it changes the catalogue:
  - pkg:catalogue/pipeline: staging-cleaning, lifecycle: Retired: nothing still running writes or reads it.
Its copies are kept by retention (decision 23).

Approve with: ./demo approve retire-staging-cleaning (as cleaning)

Proposal retire-staging-enrichment: retire staging-enrichment
Nothing still running writes or reads the staging copies enrichment made, so the location is retired.

Evidence:
  - no recipe still running (1.2) stages there: what enrichment did there runs inside a pass now, staging
nothing

Owners:
  - enrichment, for staging-enrichment: to approve

Waiting for enrichment to approve.

When it is made, it changes the catalogue:
  - pkg:catalogue/pipeline: staging-enrichment, lifecycle: Retired: nothing still running writes or reads it.
Its copies are kept by retention (decision 23).

Approve with: ./demo approve retire-staging-enrichment (as enrichment)
Approving retire-staging-cleaning

2026-12-11 08:15:38 cleaning: approval retire-staging-cleaning. Approved as cleaning, the owner of
staging-cleaning.
  Evidence: no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now,
staging nothing.

2026-12-11 08:15:38 governor: retire staging-cleaning. Nothing still running writes or reads the staging
copies cleaning made, so the location is retired.
  Evidence: no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now,
staging nothing.
  Changed: pkg:catalogue/pipeline change 61: pkg:location/staging-cleaning, lifecycle
  Rebuilt: nothing.
Approving retire-staging-enrichment

2026-12-11 08:15:38 enrichment: approval retire-staging-enrichment. Approved as enrichment, the owner of
staging-enrichment.
  Evidence: no recipe still running (1.2) stages there: what enrichment did there runs inside a pass now,
staging nothing.

2026-12-11 08:15:38 governor: retire staging-enrichment. Nothing still running writes or reads the staging
copies enrichment made, so the location is retired.
  Evidence: no recipe still running (1.2) stages there: what enrichment did there runs inside a pass now,
staging nothing.
  Changed: pkg:catalogue/pipeline change 62: pkg:location/staging-enrichment, lifecycle
  Rebuilt: nothing.

What pkg:location/sales-report holds

  name  shows         hash          made by                 landed  night            quality
  live  2026-12-31.1  d276769bbf67  daily-sales-report@1.2  02:00   2026-12-31, met  complete held (2 facts), deduplicated held (1 fact)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  retired
  daily-sales-report@1.2  pkg:catalogue/pipeline  serving, delivers to live

daily-sales-report@1.1 was retired: its fallback period ended on 2026-12-31, every cycle proved without it.

The teams' staging:

  staging-intake      intake      staged by 1.2's intake-land-orders
  staging-cleaning    cleaning    retired
  staging-enrichment  enrichment  retired

Decisions
  2026-12-11 08:15  intake  approval publish-1.2, on 2026-12-10
  2026-12-11 08:15  cleaning  approval publish-1.2, on 2026-12-10
  2026-12-11 08:15  enrichment  approval publish-1.2, on 2026-12-10
  2026-12-11 08:15  reporting  approval publish-1.2, on 2026-12-10
  2026-12-11 08:15  cleaning  approval-withdrawn publish-1.2, on 2026-12-10
  2026-12-11 08:15  cleaning  approval publish-1.2, on 2026-12-12
  2026-12-11 08:15  governor  publish daily-sales-report@1.2, on 2026-12-13: catalogue 58, 59; names moved, nothing rebuilt
  2026-12-11 08:15  intake  approval retire-1.1, on 2026-12-31
  2026-12-11 08:15  cleaning  approval retire-1.1, on 2026-12-31
  2026-12-11 08:15  enrichment  approval retire-1.1, on 2026-12-31
  2026-12-11 08:15  reporting  approval retire-1.1, on 2026-12-31
  2026-12-11 08:15  governor  retire daily-sales-report@1.1, on 2026-12-31: catalogue 60
  2026-12-11 08:15  cleaning  approval retire-staging-cleaning, on 2026-12-31
  2026-12-11 08:15  governor  retire staging-cleaning, on 2026-12-31: catalogue 61
  2026-12-11 08:15  enrichment  approval retire-staging-enrichment, on 2026-12-31
  2026-12-11 08:15  governor  retire staging-enrichment, on 2026-12-31: catalogue 62
```

`./demo decisions` lists every decision in full, each with its evidence, the catalogue changes it made and the
names it moved.

`./demo runs` lists every run since the app started; `./demo down` stops it and removes what it wrote.

## A fix that differs on purpose

From 2027 the shops' tills send refunds in the same files as sales: every order row has a `refund` column, `true`
for a refund. The sum counts a refund as a sale, so from the first night of January every region's sales are too
high. Reporting finds it and writes a fix that is meant to change the report: a fix like this can't be judged by
matching the report it replaces, since it differs on purpose. So the fix says where it differs, in words for a
person and as a rule over the orders where one can be written, and the governor checks two things each night: that
the reports agree everywhere the fix doesn't say they differ, and that where they differ, the rule accounts for it.

`./demo month` runs December quietly, as the sections above tell it (the planner's recipe, 1.2, is published and
1.1 retired), then the first week of January runs with the bug, and Reporting adds the fix:

```bash
./demo month
./demo nights 2027-01-04 2027-01-10
./demo fix
./demo nights 2027-01-11 2027-01-13
```

```

Reporting's refund fix
Since the tills began sending refunds in the same files, the sum has counted each one as a sale. Reporting
fixes it:

  - reporting-sum-by-region@1.1, the sum subtracting refunds:
    published with 1.0's contract (change 63);
  - daily-sales-report@1.3, the recipe serving with its sum asking for the fix exactly:
    added to the workshop, on trial in shadow (change 4).

It says where it differs: Refunds are subtracted from sales, not counted as sales. Columns: sales. Rule:
refund = true.

Each night the governor compares its report with live's. Where they differ, each row is expected if the rule
accounts for the change, shown for a person to sign off if it doesn't, and unexplained if it differs anywhere
the fix doesn't say it does: an unexplained row is the unhappy path.
Night 2027-01-11: live 2027-01-11.1 by daily-sales-report@1.2, shadow 2027-01-11.2 by daily-sales-report@1.3; the report differs as declared: 5 rows expected (refund = true accounts for them).
Night 2027-01-12: live 2027-01-12.1 by daily-sales-report@1.2, shadow 2027-01-12.2 by daily-sales-report@1.3; the report differs: 4 rows expected (refund = true accounts for them), 1 row the rule doesn't account for: to sign off.
Night 2027-01-13: live 2027-01-13.1 by daily-sales-report@1.2, shadow 2027-01-13.2 by daily-sales-report@1.3; the report differs as declared: 5 rows expected (refund = true accounts for them).
```

The fix is two versions. The sum's, 1.1, keeps 1.0's contract (same inputs, same guarantees), so it is published
at once, but no recipe asks for it yet: only the report's new version, 1.3, asks for it exactly. 1.3 is the recipe
serving with that one step changed, on trial in shadow beside it, with a `differs` aspect (root outcome model 1.4):

```yaml
differs: { description: "Refunds are subtracted from sales, not counted as sales.", columns: [sales], rule: "refund = true" }
```

Each row of the two reports is sorted. A row whose sales moved by exactly what the night's refunds come to in its
region (each refund counted once as a sale is now taken off: twice its amount) is **expected**. A row whose sales
moved by something else is shown with both figures for a **person to sign off**. A row that differs in any other
column, orders say, or is in only one report, is **unexplained**: the fix said nothing about it, so the night is
breached and the trial takes the unhappy path, the same as a wrong report. On 2027-01-12 one shop's old till writes
`yes` for a refund: the fix reads it as a refund, as it should, but the rule `refund = true` doesn't, so one region's
row is held for sign-off:

```bash
./demo deliveries
./demo propose
```

```
  night       live          landed  verdict  shadow        landed  verdict  report       facts match
  ...
  2027-01-09  2027-01-09.1  02:00   met      -             -       -        -            -
  2027-01-10  2027-01-10.1  02:00   met      -             -       -        -            -
  2027-01-11  2027-01-11.1  02:00   met      2027-01-11.2  02:00   met      as declared  yes
  2027-01-12  2027-01-12.1  02:00   met      2027-01-12.2  02:00   held     to sign off  yes
  2027-01-13  2027-01-13.1  02:00   met      2027-01-13.2  02:00   met      as declared  yes

2027-01-12, shadow: held, differs: 4 rows expected (refund = true accounts for them), 1 row the rule doesn't
account for: to sign off.

The recipe on trial, daily-sales-report@1.3, met its expectation 1 night in a row, of 3 needed.
The live name shows pkg:dataset/daily-sales-report?id=2027-01-13.1 (night 2027-01-13).
The shadow name shows pkg:dataset/daily-sales-report?id=2027-01-13.2 (night 2027-01-13).


Proposal sign-off-1.3-2027-01-12: sign-off daily-sales-report@1.3
Rows 1.3 says may differ, where its rule doesn't account for the difference. The location's owner checks the
figures; signed off, the rows are kept with the version, which is then validated by hand, and they join the
regression cases.

Evidence:
  - 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for -1433.92,
leaving -312.60

Owners:
  - reporting, for 2027-01-12's rows: to approve

Waiting for reporting to approve.

When it is made, it changes the catalogue:
  - pkg:catalogue/pipeline-workshop: daily-sales-report@1.3, differs: Signed off 2027-01-12's rows by hand.

Approve with: ./demo approve sign-off-1.3-2027-01-12 (as reporting)
```

The owner of the report's location, Reporting, checks the figures (the 312.60 left over is twice the refunds the old till wrote as `yes`, all to
customers in Scotland)
and signs them off. The rows are kept with the version (`differs.validated`), which marks it validated by hand, and
they join the regression cases. The night then counts as met, and publishing is proposed to every team as before,
its evidence saying how the trial differed:

```bash
./demo approve sign-off-1.3-2027-01-12
./demo propose
```

```
Approving sign-off-1.3-2027-01-12

2026-12-11 08:56:03 reporting: approval sign-off-1.3-2027-01-12. Approved as reporting, the owner of
2027-01-12's rows.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.

2026-12-11 08:56:03 governor: sign-off daily-sales-report@1.3. Rows 1.3 says may differ, where its rule
doesn't account for the difference. The location's owner checks the figures; signed off, the rows are kept
with the version, which is then validated by hand, and they join the regression cases.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.
  Changed: pkg:catalogue/pipeline-workshop change 5: pkg:outcome/daily-sales-report@1.3, differs
  Rebuilt: nothing.

Proposal publish-1.3: publish daily-sales-report@1.3
Its happy path: promote. It replaces the steps of every team below, so each team approves; then it waits for
one more night that meets its expectation. Publishing makes the live name show the report it already
delivered.

Evidence:
  - met its expectation 3 nights in a row, 2027-01-11 to 2027-01-13, of 3 needed
  - each night differing from live's only as it declares: 14 rows its rule accounts for, 1 signed off by
hand, so it is validated by hand; the quality facts matching
  - on 2027-01-13 it delivered pkg:dataset/daily-sales-report?id=2027-01-13.2, hash d7992e700349, carrying
complete held (2 facts), deduplicated held (1 fact)

```

Every team approves, and the next night's run ends the wait: 1.3 is published, live shows its report, and 1.2 is
held in shadow as the fallback. Then the first week of January, reported wrongly, is rebuilt once by 1.3 into shadow,
each night compared with what live showed:

```bash
./demo approve publish-1.3
./demo night 2027-01-14
./demo replay 2027-01-04 2027-01-10
```

```
Night 2027-01-14: live 2027-01-14.1 by daily-sales-report@1.2, shadow 2027-01-14.2 by daily-sales-report@1.3; the report differs as declared: 5 rows expected (refund = true accounts for them).
  2026-12-11 08:56:04 governor: publish daily-sales-report@1.3. Approved by all four owners, and 2027-01-14's
  run met its expectation, ending the wait.
    Evidence: approved by intake, cleaning, enrichment and reporting on the evidence up to 2027-01-13; on
  2027-01-14, the night after the last approval, it delivered pkg:dataset/daily-sales-report?id=2027-01-14.2: a
  report that differs as declared: 5 rows expected (refund = true accounts for them), the quality facts
  matching.
    Changed: pkg:catalogue/pipeline change 64: pkg:outcome/daily-sales-report@1.3, about and recipe and differs
  and visibility and expectation
    Changed: pkg:catalogue/pipeline change 65: pkg:outcome/daily-sales-report@1.2, visibility
    Moved: live now shows 2027-01-14.2 (was 2027-01-14.1)
    Moved: shadow now shows 2027-01-14.1 (was 2027-01-14.2)
    Rebuilt: nothing: the names show reports already made.

Rebuilding 2027-01-04 to 2027-01-10 with the recipe serving, into shadow
  2027-01-04: shadow 2027-01-04.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  ...
```

Every night from the 4th to the 13th now has a report from 1.3 in shadow that differs from live's only as 1.3
declares, so the governor proposes correcting the history: moving each night's live name to the report already
rebuilt. Reporting, as the location's owner, approves; nothing is built a second time:

```bash
./demo propose
./demo approve correct-2027-01-04-to-2027-01-13
```

```
Proposal correct-2027-01-04-to-2027-01-13: correct daily-sales-report@1.3
Past nights' reports, rebuilt once by 1.3 in shadow and compared, differing only as it declares. Moving each
night's live name corrects the history, rebuilding nothing.

Evidence:
  - 2027-01-04: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-05: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-06: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-07: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-08: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-09: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-10: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-11: differs as declared: 5 rows expected (refund = true accounts for them)
  - 2027-01-12: differs as declared: 4 rows expected (refund = true accounts for them), 1 row signed off by
hand
  - 2027-01-13: differs as declared: 5 rows expected (refund = true accounts for them)

Owners:
  - reporting, for the report's history: to approve

  ...

(refund = true accounts for them); 2027-01-12: differs as declared: 4 rows expected (refund = true accounts
for them), 1 row signed off by hand; 2027-01-13: differs as declared: 5 rows expected (refund = true accounts
for them).
  Moved: live now shows 2027-01-04.2 (was 2027-01-04.1)
  Moved: live now shows 2027-01-05.2 (was 2027-01-05.1)
  Moved: live now shows 2027-01-06.2 (was 2027-01-06.1)
  Moved: live now shows 2027-01-07.2 (was 2027-01-07.1)
  Moved: live now shows 2027-01-08.2 (was 2027-01-08.1)
  Moved: live now shows 2027-01-09.2 (was 2027-01-09.1)
  Moved: live now shows 2027-01-10.2 (was 2027-01-10.1)
  Moved: live now shows 2027-01-11.2 (was 2027-01-11.1)
  Moved: live now shows 2027-01-12.2 (was 2027-01-12.1)
  Moved: live now shows 2027-01-13.2 (was 2027-01-13.1)
  Rebuilt: nothing: the names show reports already made.
```

A name still shows the newest night: correcting an earlier one changes what that night's name holds, not what the
location shows now. Every row that differed on those ten nights is now a regression case, with both figures and
how it was explained: a later version of the report must make the same figures from the same night's orders.

```bash
./demo inventory
./demo regressions
./demo decisions --short
```

```

What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2027-01-14.2  d8b2d8be5bef  daily-sales-report@1.3  02:00   2027-01-14, met  complete held (2 facts), deduplicated held (1 fact)
  shadow  2027-01-14.1  ec8767e6cdf4  daily-sales-report@1.2  02:00   2027-01-14, met  complete held (2 facts), deduplicated held (1 fact)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  retired
  daily-sales-report@1.2  pkg:catalogue/pipeline  the fallback, delivers to shadow
  daily-sales-report@1.3  pkg:catalogue/pipeline  serving, delivers to live

Regression cases: rows that differed on purpose, which a later version must make the same

  night       region      sales was  now       explained   by
  2027-01-12  East        25436.84   24368.26  expected    sign-off-1.3-2027-01-12
  2027-01-12  North       23356.84   22859.58  expected    sign-off-1.3-2027-01-12
  2027-01-12  Scotland    24951.82   23205.30  signed off  sign-off-1.3-2027-01-12
  2027-01-12  South West  25838.96   25108.32  expected    sign-off-1.3-2027-01-12
  2027-01-12  Wales       20944.13   20434.47  expected    sign-off-1.3-2027-01-12
  2027-01-04  East        26022.14   25091.56  expected    correct-2027-01-04-to-2027-01-13
  2027-01-04  North       23208.81   21137.55  expected    correct-2027-01-04-to-2027-01-13
  2027-01-04  Scotland    24632.37   23723.17  expected    correct-2027-01-04-to-2027-01-13
  ...

Decisions
  ...
  2026-12-11 08:56  reporting  approval sign-off-1.3-2027-01-12, on 2027-01-13
  2026-12-11 08:56  governor  sign-off daily-sales-report@1.3, on 2027-01-13: catalogue 5
  2026-12-11 08:56  intake  approval publish-1.3, on 2027-01-13
  2026-12-11 08:56  cleaning  approval publish-1.3, on 2027-01-13
  2026-12-11 08:56  enrichment  approval publish-1.3, on 2027-01-13
  2026-12-11 08:56  reporting  approval publish-1.3, on 2027-01-13
  2026-12-11 08:56  governor  publish daily-sales-report@1.3, on 2027-01-14: catalogue 64, 65; names moved, nothing rebuilt
  2026-12-11 08:56  reporting  approval correct-2027-01-04-to-2027-01-13, on 2027-01-14
  2026-12-11 08:56  governor  correct daily-sales-report@1.3, on 2027-01-14; names moved, nothing rebuilt
```

## What is here

| | |
|---|---|
| `catalogue.yaml` | The demo's catalogue, a log of changes: an `owner` aspect added with no new code (a schema and a later capability model), every team's step with its owner, contract and cost (a `cost` aspect added the same way), and the report's recipe as the teams run it; the report's location and its expectation (slice 6) |
| `problems.yaml` | What the report starts from and must reach, in the terms of the contracts, and which costs matter, in order |
| `schemas/` | The schemas the catalogue names |
| `data/` | The shops' files for a week of nights (2026-12-04 to 2026-12-10), a night with a till fault (2026-12-11), spare nights (2026-12-12 to 31), January's nights with refunds (2027-01-04 to 14; on 2027-01-12 one shop's old till writes `yes`), and the customers. Made by `scripts/make-sample-data.py <night>...` (`--till-fault` or `--till-yes` before a night), deterministic, committed |
| `demo` | Starts the app, runs nights by the teams' recipe or the plan, explains the recipe, plans the report (with the steps it fuses into one pass), shows the evidence, puts the plan on trial in shadow and shows each night's deliveries |
| `.run/` | What a running demo writes: the store (staging copies and reports), `records/runs.jsonl` (one line per run, with each step's passes and copies), `records/topology.jsonl`, `records/deliveries.jsonl` (one line per delivered report) and `records/workshop.yaml` (the workshop, where the planner's recipe goes on trial), a copy of `catalogue.yaml` and `schemas/` the governor appends to, and `records/decisions.jsonl` (approvals included) and `records/regressions.jsonl` (rows that differed on purpose). Removed by `./demo down` |

The app is `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`). It depends on the framework only; the
build fails if it depends on the pricing demo, or the pricing demo on it (`checkFrameworkDependencies`).

## Act 2, slice 0: the shops sell books

Act 2 is told by `./demo tour partners` and [its guide](../docs/partners-guide.md); the plan is
`docs/history/pipeline-partners-plan.md`. From February 2027 the shops' files also say which book was
sold and how many. A new team, Stock, adds up each night's sales by book, from the orders Intake has already checked
and staged for the sales report:

```bash
./demo night 2027-02-01
./demo books
./demo shelves
```

`books` publishes Stock's step, and the planner makes the recipe: remove duplicates and add up, in one pass. Every
night after that is added up too, once its report is out. `shelves` says what is left in each shop, what is running
low, and which nights it knows nothing about; `./demo shelves york 2027-02-05` looks at one shop, or at an earlier
night.

## Act 2, slice 1: a file that didn't come

The books come from two suppliers, who each send a list of new and withdrawn ones every Monday. `books` asks them for it.
Nobody here makes those lists, so all we can do is say what we expect, notice when it doesn't come, and chase:

```bash
./demo night 2027-02-08
./demo expectations
```

```text
Resting on other people:
  The book list is current, for Monday 8 February: waiting for Quillmark
    Tern and Thistle's list: came Monday 8 February 05:00
    Quillmark's list: late: due Monday 8 February, chased Tuesday 9 February 06:00, needed by Friday 12 February 06:00
```

The night's report went out as usual, and Quillmark's books are as they were on 1 February, which `./demo shelves` and
`./demo book-list` both say. Run the nights of the 9th and the 10th, and the list comes in Thursday's post.
`./demo expectations 2027-02-09` looks back at how things stood. `./demo progress` shows how far each piece of work has got
(new, started, running, complete, then success or failed) beside where its expectation stands, and `./demo progress BK-017-1`
tells one day by day.

The suppliers are played by a program of their own (`pipeline-demo-outsiders`), which sees only what is posted to them,
in `.run/records/post/`. What each will send, and when, is in `outsiders/`.

## Act 2, slice 2: an order that outlives the night

By the night of 5 February a popular book is running low in four shops, and the governor proposes buying more. It spends
money, so a person decides:

```bash
./demo nights 2027-02-02 2027-02-05
./demo propose
./demo approve order-BK-017-1
./demo nights 2027-02-06 2027-02-07
./demo expectations
```

The shops expect it by Friday 12 February, and the other dates are worked back from that: confirmed by Monday, sent
by Wednesday. What the wholesaler tells us is kept as its word. Only our own count of the books meets the expectation,
and is what `./demo shelves` adds. Stop the app at any point on the way and start it again: the order is still followed,
and the wholesaler is not asked twice.

When to order, and how much, is in `wholesaler.yaml`.

## Act 2, slice 3: in danger before it is late

On Monday the wholesaler's word comes, and it can't do all of it. Nothing is late, but Friday can't be met:

```text
  Enough of The Long Letter in every shop, for Friday 12 February: waiting for the wholesaler
    In danger: the wholesaler can send 160 of the 240 by Friday 12 February, and the other 80 on Monday 22 February
```

`./demo propose` offers two ways out, and approving either closes the other:

| Way out | What it does |
|---|---|
| `./demo approve new-date-BK-017-1` | The shops expect the rest on Monday 22 February instead. It costs no more |
| `./demo approve buy-elsewhere-BK-017-1` | Keeps Friday, by buying the other 80 from the other wholesaler for £96.00 more |

Say you buy elsewhere. One expectation is now two orders, and the record shows both came from it:

```bash
./demo approve buy-elsewhere-BK-017-1
./demo expectations
./demo nights 2027-02-08 2027-02-11
./demo expectations
```

```text
  Enough of The Long Letter in every shop, for Friday 12 February: waiting for the wholesaler and the other wholesaler
    Order BK-017-1, 160 copies of The Long Letter: waiting, due Friday 12 February
      was 240 copies, until you agreed to change it on Monday 8 February
      told it is confirmed, Monday 8 February: 160 copies, here on Friday 12 February, and 80 on Monday 22 February
      to hear that it is sent by Wednesday 10 February 18:00
    Order BK-017-2, 80 copies of The Long Letter: waiting, due Friday 12 February
```

By Friday both have come, and the expectation is met: 80 counted from one, and 159 from the other, which said 160.

A new date is a change to the expectation itself, so follow that run to the night of 21 February. `./demo expectations 2027-02-07`
still shows what was expected that day. Choose neither, and the expectation isn't met by the end of Friday.

A run started before this slice needs `./demo books` once more before it can buy elsewhere.

## Act 2, slice 4: worked out by somebody else

February's VAT needs an accountant. We have the totals. They know what carries VAT, and what each shop paid elsewhere.

```bash
./demo nights 2027-02-12 2027-02-28
./demo vat
./demo mornings 2027-03-05
./demo mornings 2027-03-09
./demo vat
```

The totals go out on 1 March, the first morning after the month. The shops' files end there, so `mornings` lets the days
go on without a night's run. On Friday 5 March the figures come back, and go straight back again:

```text
  Friday 5 March, 06:00: in the post, February's VAT, worked out: sent back, since for leeds, the purchases
    are £191.60 where we sent £186.81.
```

The accountant had used the wholesaler's invoice, and one copy on it was never in the box. On Tuesday the 9th it is right:

```text
  shop     sales      purchases  VAT on sales  VAT on costs  to pay
  bristol  113539.82  191.60     441.17        187.60        253.57
  cardiff  115077.85  191.60     479.13        305.25        173.88
  glasgow  111644.78  191.60     456.21        544.80        owed 88.59
  leeds    114348.57  186.81     477.42        212.40        265.02
  norwich  114797.62  239.60     484.88        96.15         388.73
  york     109147.29  239.60     473.13        618.00        owed 144.87
```

Two names stand behind it: ours for the sales and purchases, the accountant's for the VAT. We never work the VAT out,
not even to compare. We check that it was worked from what we sent, and that its sums add up. (York and Norwich paid more
for their books here because theirs were bought elsewhere.)

A person sends each shop's return. The demo sends and pays nothing, and none of this is tax advice.

## Act 2, slice 5: a new request, and no new pipeline

A site that ranks books, Wellthumbed, asks how many copies of each were sold in the month. See what it wants, and what
may leave:

```bash
./demo popularity
./demo popularity agree
```

Nothing goes until you agree. After that each month goes on the first morning after it, expected by the 3rd:

```text
The planner started from the sales by book we keep for each night. Its plan has one step: stock-popular-titles.
It reads none of the shops' files. Made from them again, each night would take 2 reads.

February went on Monday 1 March, expected by Wednesday 3 March.
46511 copies of 360 books. Not counted, and not named to them: york. The first ten:

  BK-017  The Long Letter        279
  BK-137  A Second Voyage        224
```

The planner is told what the delivery log holds, and only what is true of every night. So nobody builds a second
pipeline: the sales were landed, checked and added up for the shelves already.

What may leave is part of what is expected (`popularity.yaml`): four columns and no others. It is checked at the door,
whatever the step says it did, along with every value, so no shop or customer is named. York hasn't agreed, so its
sales aren't counted. If a month isn't ready by the 3rd, the site is told it is late.

## Act 2, slice 6: asking about now

A book is ordered, and then its supplier withdraws it. In a fresh run (this needs [uv](https://docs.astral.sh/uv/)):

```bash
./demo night 2027-02-01
./demo books
./demo nights 2027-02-02 2027-02-18
./demo approve order-BK-040-1
./demo nights 2027-02-19 2027-02-21
./demo touches BK-040
```

Nobody has the whole picture, so ask what it touches:

```text
What A Second Orchard (BK-040) touches, on the morning of Monday 22 February
Quillmark withdrew it, by its list for Monday 22 February.

On the shelves:
  Bristol: 18 left, and no more will be ordered
  ...
Expected:
  Order BK-040-1, 240 copies of A Second Orchard, for Friday 26 February: waiting
    -> the governor proposes cancel-BK-040-1
  Enough of A Second Orchard in every shop, for Friday 26 February: waiting (through order BK-040-1)
```

Then ask who we depend on:

```bash
./demo without the wholesaler
```

It names the open expectations that couldn't be met, what couldn't be made again, and what would go on without them. Last,
cancel the order. That can be done until the wholesaler says it is sent:

```bash
./demo approve cancel-BK-040-1
./demo expectations
```

The expectation is called off, with why and by whom: neither met nor missed, and nobody is chased for it.

The app makes a graph of what rests on what from its records, each time it is asked (`GET /now`), and keeps no copy. The
questions are asked of it by a small Python tool using NetworkX, in `amorphic-systems/present`, which knows nothing of
books. What each outcome is worked out from is in its `rests` aspect, and what each is called in
`uses.yaml`.

## Act 3, slice 0: one late file

Act 3 is told by `./demo tour network` and [its guide](../docs/network-guide.md); the plan is
`docs/history/pipeline-network-plan.md`.

Until now nothing knew that a shop's file was missing. The night passed every check, and figures short of a shop went to
the popularity site and the accountant. From a fresh start, ask the shops for their files, then hold one back:

```bash
./demo night 2027-02-01
./demo books
./demo popularity agree
./demo shops
./demo nights 2027-02-02 2027-02-27
./demo night 2027-02-28 --without leeds
```

```
Night 2027-02-28: stopped, nothing delivered. step 'intake': the night is held, since no file has come from
  Leeds
  Monday 1 March, 06:00: in the post, Tern and Thistle's list for Monday 1 March, Quillmark's list for Monday
    1 March; February's totals can't go to the accountant: the sales aren't added up for 2027-02-28; February's
    popular books can't go to Wellthumbed: the sales aren't added up for 2027-02-28; Leeds' file for Sunday 28
    February hasn't come, so Leeds has been chased; February's popular books: in danger, since all it rests on
    must be here by Wednesday 3 March 12:00, and may not be until Thursday 4 March 07:30, because Leeds' file for
    Sunday 28 February is late.
```

The report is late, and nothing short has left. `./demo progress` shows which shop everything waits for. Leeds says the
next day when its file will come, and sends it the day after. The night is run as soon as it is here:

```bash
./demo mornings 2027-03-02
./demo mornings 2027-03-03
```

```
The mornings up to Tuesday 2 March, with no night's files before them:
  Tuesday 2 March, 06:00: in the post, word from Leeds, that its file will come by Wednesday 3 March 06:00;
    February's popular books: out of danger, since Leeds says that its file will come by Wednesday 3 March 06:00.
The mornings up to Wednesday 3 March, with no night's files before them:
  Wednesday 3 March, 06:00: in the post, Leeds' file for Sunday 28 February; the night of Sunday 28 February
    was held, and has been run now that every shop's file is in.
```

February's totals and the popularity report go that same morning, whole. The night's report stays late, since it was.
The plan for the rest is in [docs/history/pipeline-network-plan.md](../docs/history/pipeline-network-plan.md).

## Act 3, slice 1: what rests on what

Each pipeline says only what it rests on itself, for which nights, and how long it needs once that is there. The network
is worked out from those. This is the same run, had Leeds' file come in time:

```bash
./demo network
```

```
What rests on what, on the morning of Monday 1 March, for the night of Sunday 28 February
                                 the expectation  no later than     needs it by       what it rests on
Every shop's file is in          met              Thu 4 Mar 06:00
  The daily sales report         met              Mon 1 Mar 07:00   Mon 1 Mar 06:00   here
    Sales by book, every night   met              Mon 1 Mar 07:00   Mon 1 Mar 06:30   here
      The VAT, worked out        on track         Wed 31 Mar 18:00  Wed 24 Mar 18:00  28 of 28 nights here
      The month's popular books  met              Wed 3 Mar 18:00   Wed 3 Mar 12:00   28 of 28 nights here
```

"Needs it by" is worked back from the expectation. The two at the bottom rest on the same nights, and the VAT can wait three
weeks longer for them. `./demo network 2027-02-11` shows an earlier morning.

## Act 3, slice 2: what one late file means to each

Hold Leeds' file back, as in slice 0, and ask on the Monday:

```bash
./demo network 2027-03-01
```

```
What rests on what, on the morning of Monday 1 March, for the night of Sunday 28 February
                                 the expectation  no later than     needs it by       what it rests on
Every shop's file is in          LATE             Thu 4 Mar 06:00
  The daily sales report         LATE             Mon 1 Mar 07:00   Mon 1 Mar 06:00   late until Thu 4 Mar 06:00
    Sales by book, every night   LATE             Mon 1 Mar 07:00   Mon 1 Mar 06:30   late until Thu 4 Mar 07:00
      The VAT, worked out        on track         Wed 31 Mar 18:00  Wed 24 Mar 18:00  27 of 28 nights here, 1 late until Thu 4 Mar 07:30
      The month's popular books  IN DANGER        Wed 3 Mar 18:00   Wed 3 Mar 12:00   27 of 28 nights here, 1 late until Thu 4 Mar 07:30

It starts here: Leeds' file for Sunday 28 February is late. There is no word of when it will come, and it is
  given up on Thursday 4 March 06:00.
  The VAT, worked out: can wait for it until Wed 24 Mar 18:00.
  The month's popular books: can't wait for it past Wed 3 Mar 12:00.
```

The last two miss the same night, and only one is in danger. Nothing of it is late yet, so there is time to do something.
On Tuesday Leeds says Wednesday morning, which is soon enough, and the danger is over before the file is here:

```bash
./demo progress popular books
```

```
February's popular books, for Wednesday 3 March: expected of us
              new  started  running  complete  success   the expectation
  Mon 1 Mar   ●                                      IN DANGER
              all it rests on must be here by Wednesday 3 March 12:00, and may not be until
              Thursday 4 March 07:30, because Leeds' file for Sunday 28 February is late
  Tue 2 Mar   ●                                      on track
              Leeds says that its file will come by Wednesday 3 March 06:00
  Wed 3 Mar   ●──────────────────────●─────────●     met
              sent to Wellthumbed
```

With `--without york` instead, the word is Thursday. The danger stays, and on the Wednesday the expectation isn't met.

## Act 3, slice 3: the picture, morning by morning

The same, drawn. After the run above, let the mornings go on until the file has come:

```bash
./demo mornings 2027-03-04
./demo picture
```

It writes one page, `.run/network.html`, and opens it. There is a picture for each morning that something changed, from the
one before the trouble until it was over, with what changed in words. A solid red arrow is lateness that reaches the next
pipeline. A dashed one, ended by a bar, is lateness that one has time for, so it goes no further: on the Monday it reaches
the popular books and stops short of the VAT.

`./demo picture 2027-02-08 2027-02-11` draws the mornings you name. Mornings that look the same are drawn once.
