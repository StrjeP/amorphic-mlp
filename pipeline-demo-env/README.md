# The data pipeline demo

A second demo beside the pricing tour, built on the same framework (`amorphic-systems/`). The plan, its story
and its decisions are in [`docs/data-pipeline-demo-plan.md`](../docs/data-pipeline-demo-plan.md).

Four teams run a nightly pipeline, one after another, that turns a day's orders from the shops into a daily sales
report. Each team checks what it is handed before trusting it, and keeps its own staging copy so it can rerun its
part on its own. The report is right, but the orders are read eight times and staged three times. Slices 0 to 5
show the pipeline as it is today, which of its checks add nothing, and a cheaper plan the planner finds from the
contracts and costs, run as a graph with the orders and the customers side by side and three teams' steps fused
into one pass, with the quality facts each step measures carried with the data to the report; later slices have
the governor prove it in shadow.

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

The report, reports/daily-sales/2026-12-10.csv:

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
  reporting-sum               complete      yes   orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10.csv

Side by side: intake and enrichment-customers, since neither takes from the other.
8 passes, 3 copies.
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

The report, reports/daily-sales/2026-12-10.csv:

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
  reporting-sum-by-region  complete      yes   orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10.csv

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
  reporting-sum-by-region  complete      yes   orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10.csv
```

`./demo runs` lists every run since the app started; `./demo down` stops it and removes what it wrote.

## What is here

| | |
|---|---|
| `catalogue.yaml` | The demo's catalogue, a log of changes: an `owner` aspect added with no new code (a schema and a later capability model), every team's step with its owner, contract and cost (a `cost` aspect added the same way), and the report's recipe as the teams run it |
| `problems.yaml` | What the report starts from and must reach, in the terms of the contracts, and which costs matter, in order |
| `schemas/` | The schemas the catalogue names |
| `data/` | The shops' files for the sample night (2026-12-10), a night with a till fault (2026-12-11), and the customers. Made by `scripts/make-sample-data.py 2026-12-10 --till-fault 2026-12-11`, deterministic, committed |
| `demo` | Starts the app, runs nights by the teams' recipe or the plan, explains the recipe, plans the report (with the steps it fuses into one pass) and shows the evidence |
| `.run/` | What a running demo writes: the store (staging copies and reports), `records/runs.jsonl` (one line per run, with each step's passes and copies) and `records/topology.jsonl`. Removed by `./demo down` |

The app is `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`). It depends on the framework only; the
build fails if it depends on the pricing demo, or the pricing demo on it (`checkFrameworkDependencies`).
