# The data pipeline demo

A second demo beside the pricing tour, built on the same framework (`amorphic-systems/`). The plan, its story
and its decisions are in [`docs/data-pipeline-demo-plan.md`](../docs/data-pipeline-demo-plan.md).

Four teams run a nightly pipeline, one after another, that turns a day's orders from the shops into a daily sales
report. Each team checks what it is handed before trusting it, and keeps its own staging copy so it can rerun its
part on its own. The report is right, but the orders are read eight times and staged three times. Slices 0 to 3
show the pipeline as it is today, which of its checks add nothing, and a cheaper plan the planner finds from the
contracts and costs, run as a graph with the orders and the customers side by side; later slices bundle it into
fewer passes and have the governor prove it in shadow.

## Run it

You need Java 21 and `jq`. No Docker: the whole pipeline runs in one app.

```bash
./demo run
```

It builds and starts the app (port 8200; `APP_PORT` moves it), runs the report for the sample night, and shows
what each team's step did:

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
    team        step                       kind       passes  copies
    enrichment  enrichment-pick-customers  transform  0       0
    intake      intake-land-orders         transform  1       1
    cleaning    cleaning-dedupe            transform  1       1
    enrichment  enrichment-join-customers  transform  1       1
    reporting   reporting-sum-by-region    transform  1       0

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

The planner's plan: 4 passes and 3 copies, in 5 steps. The recipe the teams run: 8 passes and 3 copies, in 9 steps.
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
  the planner's plan                  1     4 passes, 3 copies  4 passes, 3 copies
```

`./demo run-plan` runs the planner's recipe (private to the planner, outcome 1.2) on the same steps: it delivers
the same report in 4 passes and 3 copies. Later slices run it beside the teams' recipe as a shadow, and bundle its
steps into fewer passes.

## Two branches, side by side

Enrichment's join used to read the customer list behind its contract's back. Join 2.0 takes it as an input, from
a step of Enrichment's own that picks the night's list, and 1.0 is withdrawn (catalogue changes 42 to 46). The
customers are now a branch of the pipeline beside the orders, and a recipe is a graph: each step takes from the
input or from earlier steps, and steps that don't take from each other run at the same time. `./demo plan` draws
the plan as a graph, and both `./demo run` and `./demo run-plan` say what ran side by side.

`./demo runs` lists every run since the app started; `./demo down` stops it and removes what it wrote.

## What is here

| | |
|---|---|
| `catalogue.yaml` | The demo's catalogue, a log of changes: an `owner` aspect added with no new code (a schema and a later capability model), every team's step with its owner, contract and cost (a `cost` aspect added the same way), and the report's recipe as the teams run it |
| `problems.yaml` | What the report starts from and must reach, in the terms of the contracts, and which costs matter, in order |
| `schemas/` | The schemas the catalogue names |
| `data/` | The shops' files for the sample night and the customers. Made by `scripts/make-sample-data.py <night>`, deterministic, committed |
| `demo` | Starts the app, runs nights by the teams' recipe or the plan, explains the recipe, plans the report and shows the evidence |
| `.run/` | What a running demo writes: the store (staging copies and reports), `records/runs.jsonl` (one line per run, with each step's passes and copies) and `records/topology.jsonl`. Removed by `./demo down` |

The app is `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`). It depends on the framework only; the
build fails if it depends on the pricing demo, or the pricing demo on it (`checkFrameworkDependencies`).
