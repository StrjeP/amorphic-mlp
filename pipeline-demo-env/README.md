# The data pipeline demo

A second demo beside the pricing tour, built on the same framework (`amorphic-systems/`). The plan, its story
and its decisions are in [`docs/data-pipeline-demo-plan.md`](../docs/data-pipeline-demo-plan.md).

Four teams run a nightly pipeline, one after another, that turns a day's orders from the shops into a daily sales
report. Each team checks what it is handed before trusting it, and keeps its own staging copy so it can rerun its
part on its own. The report is right, but the orders are read eight times and staged three times. Slices 0 and 1
show the pipeline as it is today and which of its checks add nothing; later slices have the planner find a
shorter path and the governor prove it in shadow.

## Run it

You need Java 21 and `jq`. No Docker: the whole pipeline runs in one app.

```bash
./demo run
```

It builds and starts the app (port 8200; `APP_PORT` moves it), runs the report for the sample night, and shows
what each team's step did:

```
Night 2026-12-10: the daily sales report, by the pipeline the teams run today
Recipe pkg:outcome/daily-sales-report@1.0, written by hand: each team's steps, one after another.

  team        step                        passes  copies  rows read  staged
  intake      intake                      1       1       2054       staging/intake/2026-12-10/orders.csv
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

4 of 8 steps add nothing: each checks what an earlier team already made true.
```

This is what the contracts claim, if every step keeps its word. Whether they do is for the evidence of runs to
show, in later slices.

`./demo runs` lists every run since the app started; `./demo down` stops it and removes what it wrote.

## What is here

| | |
|---|---|
| `catalogue.yaml` | The demo's catalogue, a log of changes: an `owner` aspect added with no new code (a schema and a later capability model), every team's step with its owner and contract, and the report's recipe as the teams run it |
| `problems.yaml` | What the report starts from and must reach, in the terms of the contracts |
| `schemas/` | The schemas the catalogue names |
| `data/` | The shops' files for the sample night and the customers. Made by `scripts/make-sample-data.py <night>`, deterministic, committed |
| `demo` | Starts the app, runs nights and explains the recipe |
| `.run/` | What a running demo writes: the store (staging copies and reports), `records/runs.jsonl` (one line per run, with each step's passes and copies) and `records/topology.jsonl`. Removed by `./demo down` |

The app is `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`). It depends on the framework only; the
build fails if it depends on the pricing demo, or the pricing demo on it (`checkFrameworkDependencies`).
