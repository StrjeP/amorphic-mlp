# The data pipeline demo in detail

**You don't need this page to follow the demo.** It is the reference: what each part added, in the order it was built, with
output from real runs. New here? Read the [short page](../README.md) and run the tour.

A second demo beside the pricing tour, built on the same framework (`framework/`). The plan, its story
and its decisions are in [`docs/history/data-pipeline-demo-plan.md`](../../../docs/history/data-pipeline-demo-plan.md).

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

To see it in plain words, run `./demo tour simple` (a small pipeline with one check too many), `./demo tour` (four teams),
then `./demo tour refunds` (the fix that is meant to change the figures). Enter approves each proposal, and `--no-pause`
runs straight through. With it nobody is asked, so the record says `the tour, for intake, approved` in place of
`intake approved`. `DEMO_APPROVER="Ann"` in front of a command records who answered for the owners in the same way.
The tours leave out the night a check stops both pipelines and the night the new one is late: the
guide has both. To walk through it by hand, follow the [step-by-step guide](guide.md). Each
section below shows what a slice (a piece of the building work) added.

**Act 2, "Work you don't run"**, is told in two short tours: `./demo tour order` (one order that can't all come in
time) and `./demo tour accountant` (figures sent out, and checked on return). Each takes about two minutes (both need
[uv](https://docs.astral.sh/uv/)). The shops sell books, and what they expect rests on suppliers, a wholesaler and
an accountant. Its [step-by-step guide](guide-work-you-dont-run.md) starts from a fresh run, with no need of act 1,
and [an article](article-work-you-dont-run.md) says what it shows.

**Act 3, "One late file"**, is `./demo tour network` (under two minutes). One shop's file is late, and each pipeline
that rests on it works out what that means for itself. Its [step-by-step guide](guide-one-late-file.md) starts from a
fresh run, and [an article](article-one-late-file.md) says what it shows.

## Older words for the same things

The commands were put in plainer words on 22 December 2026. The code, the JSON and older records still use the first
column:

| In the code and the records | What the commands print |
|---|---|
| `pkg:outcome/daily-sales-report@1.2`, a recipe's address | `daily-sales-report 1.2` |
| `pkg:dataset/daily-sales-report?id=2026-12-10.1`, a report's address | `2026-12-10.1` |
| `pkg:catalogue/pipeline`, `pkg:catalogue/pipeline-workshop` | `the catalogue`, `the workshop` |
| `staged` | `copy kept in` |
| a bundle, or fused steps | `joined`, `in one pass` |
| `breached`, `held` | `NOT MET`, `for a person` |
| a quality fact that held | a check that passed |
| `differs as declared` | `differs only where it should`, or `as intended` in the table |
| a cycle let go | `still kept for: no, since ...` |
| `approval`, `wait-stopped`, `publish` and the other kinds of decision | `approved`, `didn't go ahead with`, `put ... into use` |
| `regressions` | figures that changed on purpose |

## Run it

You need Java 21, `jq` and `python3`. No Docker: the whole pipeline runs in one app.

```bash
./demo run
```

It builds and starts the app (port 8200; `APP_PORT` moves it), runs the report for the sample night, and shows
what each team's step did, and what each check found:

```
Night 2026-12-10: the daily sales report, by the pipeline the teams run today
Its recipe, daily-sales-report 1.1, was written by hand, from each team's own steps.

  team        step                        passes  copies  rows read  copy kept in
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

What was checked on the way, and what each check found. These results are kept with the report.

  step                        the orders are  passed  found                                     in
  intake                      complete        yes     rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-check              complete        yes     rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-dedupe             deduplicated    yes     duplicates removed 60, rows checked 2054  staging/cleaning/2026-12-10/orders.csv
  enrichment-check            deduplicated    yes     rows checked 1994, rows rejected 0        staging/cleaning/2026-12-10/orders.csv
  reporting-check-fields      complete        yes     rows checked 1994, rows rejected 0        staging/enrichment/2026-12-10/orders.csv
  reporting-check-duplicates  deduplicated    yes     rows checked 1994, rows rejected 0        staging/enrichment/2026-12-10/orders.csv
  reporting-sum               complete        yes     orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10/3cc277e1032b.csv

Side by side: intake and enrichment-customers, since neither needs the other.
8 passes, 3 copies.

This is the live report for the night, 2026-12-10.1.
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
The pipeline the teams run today, and what each step adds
Each step says what it needs and what it guarantees; together that is its contract. A check only looks at
the orders and guarantees something about them. A transform makes new data. This is daily-sales-report 1.1.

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

  Cleaning's cleaning-check adds nothing, since the orders from intake are already complete: Intake's
    intake made them so.
  Enrichment's enrichment-check adds nothing, since the orders from cleaning-dedupe are already
    deduplicated: Cleaning's cleaning-dedupe made them so.
  Reporting's reporting-check-fields adds nothing, since the orders from enrichment-join are already
    complete: Intake's intake made them so, and cleaning-dedupe and enrichment-join kept them so.
  Reporting's reporting-check-duplicates adds nothing, since the orders from enrichment-join are already
    deduplicated: Cleaning's cleaning-dedupe made them so, and enrichment-join kept them so.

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
The planner's own way to make the report
Nobody wrote it. The planner worked it out from what each step needs, what it guarantees and what it costs,
looking for the fewest passes, then the fewest copies. A pass is one reading of the night's orders.

  The plan:
    team        step                         kind       passes  copies
    enrichment  enrichment-pick-customers    transform  0       0
    intake      intake-land-orders           transform  1       1
    3 teams     one pass:                    joined     1       0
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

  What each step takes from (<-). Steps on one line run side by side.
    enrichment-pick-customers <- the night    intake-land-orders <- the night
    cleaning-dedupe <- intake-land-orders
    enrichment-join-customers <- cleaning-dedupe + enrichment-pick-customers
    reporting-sum-by-region <- enrichment-join-customers

  In one pass: cleaning-dedupe, enrichment-join-customers and reporting-sum-by-region each work on one order at
  a time. So the planner joins them: the orders are read once for all 3, and no copies are kept in between.
  Together they need the customers, night and orders, and give the report.

The planner's plan: 2 passes and 1 copy, in 5 steps, three of them in one pass. The recipe the teams run: 8
passes and 3 copies, in 9 steps.
The plan leaves out the teams' checks: each only confirms what an earlier step has already made true.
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
  recipe                  runs  the catalogue says  measured
  daily-sales-report 1.1  2     8 passes, 3 copies  8 passes, 3 copies
  the planner's plan      1     2 passes, 1 copy    2 passes, 1 copy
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
  team        step                       passes  copies  rows read  copy kept in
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

What was checked on the way, and what each check found. These results are kept with the report.

  step                     the orders are  passed  found                                     in
  intake-land-orders       complete        yes     rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-dedupe          deduplicated    yes     duplicates removed 60, rows checked 2054  pass:cleaning/2026-12-10/orders
  reporting-sum-by-region  complete        yes     orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10/3cc277e1032b.csv

Side by side: enrichment-pick-customers and intake-land-orders, since neither needs the other.
In one pass: cleaning-dedupe, enrichment-join-customers and reporting-sum-by-region read the orders once
between them, and keep no copies.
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
Its recipe, daily-sales-report 1.1, was written by hand, from each team's own steps.

  team        step                  passes  copies  rows read  copy kept in
  enrichment  enrichment-customers  0       -       400

The run stopped: step 'intake': 3 row(s) of norwich.csv fail the field check; the first, row 82: a field is missing

What was checked before it stopped, and what each check found:

  step    the orders are  passed  found                              in
  intake  complete        NO      rows checked 376, rows rejected 3  shops/2026-12-11/norwich.csv

Side by side: intake and enrichment-customers, since neither needs the other.
0 passes, 0 copies.
```

The planner's plan has no checks of its own, so its report carries fewer facts, each measured by the step that
makes it so, one of them inside the pass (`./demo run-plan`):

```
  step                     the orders are  passed  found                                     in
  intake-land-orders       complete        yes     rows checked 2054, rows rejected 0        staging/intake/2026-12-10/orders.csv
  cleaning-dedupe          deduplicated    yes     duplicates removed 60, rows checked 2054  pass:cleaning/2026-12-10/orders
  reporting-sum-by-region  complete        yes     orders counted 1994, rows checked 1994    reports/daily-sales/2026-12-10/3cc277e1032b.csv
```

## Delivered, in live and shadow

The report is an outcome that lands somewhere: the catalogue names its location, `pkg:location/sales-report`,
with two environments, live and shadow, each showing one report. The published recipe delivers to live, where the board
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
On trial: daily-sales-report 1.2, the planner's recipe
The planner has put it in the workshop, where new recipes are kept until they earn their place.
It now runs in shadow: every night, beside the recipe in use and on the same orders. Its report is kept and
compared. The board still gets the usual one.

What is expected of it, every night: a report that is complete, with nothing counted twice, by 07:00 (its
owners are told at 06:00 if it isn't there), and exactly the same as the live one. After 7 nights in a row
like that, it can be proposed for use. A night that misses is reported to its owners, and doesn't count.

A week of nights, each run at 02:00 the morning after (simulated)
Night 2026-12-04: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-05: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-06: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-07: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-08: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-09: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-10: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.

Each night's report, as things stood at 2026-12-22 20:56

  night       live          came   expected  shadow        came   expected  compared  same checks
  2026-12-04  2026-12-04.1  02:00  met       2026-12-04.2  02:00  met       the same  yes
  2026-12-05  2026-12-05.1  02:00  met       2026-12-05.2  02:00  met       the same  yes
  2026-12-06  2026-12-06.1  02:00  met       2026-12-06.2  02:00  met       the same  yes
  2026-12-07  2026-12-07.1  02:00  met       2026-12-07.2  02:00  met       the same  yes
  2026-12-08  2026-12-08.1  02:00  met       2026-12-08.2  02:00  met       the same  yes
  2026-12-09  2026-12-09.1  02:00  met       2026-12-09.2  02:00  met       the same  yes
  2026-12-10  2026-12-10.1  02:00  met       2026-12-10.2  02:00  met       the same  yes

The recipe on trial, daily-sales-report 1.2, has met its expectation 7 nights in a row, of 7 needed, so it is
proposed for use: see ./demo propose.
The latest live report is 2026-12-10.1, for the night of 2026-12-10.
The latest shadow report is 2026-12-10.2, for the night of 2026-12-10.
```

Same hash, same report: only a mismatch would be compared row by row. The quality facts match as far as the
expectation asks: both reports are complete and deduplicated, though the trial's recipe has fewer steps saying so.

Then a late night: the trial's run is held back until 07:15 on 2026-12-12. At 06:30 nothing has come, and the
absence is a state of its own: the owners are told. At 07:15 it lands, after the give-up time, so the expectation isn't
met. The live report is untouched: live shows the teams' report for the night.

```bash
./demo night 2026-12-12 --shadow-late
./demo deliveries --at 2026-12-13T06:30:00Z
./demo deliveries
```

```
Night 2026-12-12: version 1.1 made the live report, and 1.2 made one in shadow, starting late, at 07:15:
  exactly the same.

Each night's report, as things stood at 2026-12-13 06:30

  night       live          came   expected  shadow        came   expected  compared  same checks
  2026-12-04  2026-12-04.1  02:00  met       2026-12-04.2  02:00  met       the same  yes
  2026-12-05  2026-12-05.1  02:00  met       2026-12-05.2  02:00  met       the same  yes
  2026-12-06  2026-12-06.1  02:00  met       2026-12-06.2  02:00  met       the same  yes
  2026-12-07  2026-12-07.1  02:00  met       2026-12-07.2  02:00  met       the same  yes
  2026-12-08  2026-12-08.1  02:00  met       2026-12-08.2  02:00  met       the same  yes
  2026-12-09  2026-12-09.1  02:00  met       2026-12-09.2  02:00  met       the same  yes
  2026-12-10  2026-12-10.1  02:00  met       2026-12-10.2  02:00  met       the same  yes
  2026-12-12  2026-12-12.1  02:00  met       -             -      late      -         -

2026-12-12, shadow: late, with nothing by the chase at 06:00; the owners are told.

The recipe on trial, daily-sales-report 1.2, has met its expectation 7 nights in a row, of 7 needed, so it is
proposed for use: see ./demo propose.
The latest live report is 2026-12-12.1, for the night of 2026-12-12.

Each night's report, as things stood at 2026-12-22 20:56

  night       live          came   expected  shadow        came   expected  compared  same checks
  2026-12-04  2026-12-04.1  02:00  met       2026-12-04.2  02:00  met       the same  yes
  2026-12-05  2026-12-05.1  02:00  met       2026-12-05.2  02:00  met       the same  yes
  2026-12-06  2026-12-06.1  02:00  met       2026-12-06.2  02:00  met       the same  yes
  2026-12-07  2026-12-07.1  02:00  met       2026-12-07.2  02:00  met       the same  yes
  2026-12-08  2026-12-08.1  02:00  met       2026-12-08.2  02:00  met       the same  yes
  2026-12-09  2026-12-09.1  02:00  met       2026-12-09.2  02:00  met       the same  yes
  2026-12-10  2026-12-10.1  02:00  met       2026-12-10.2  02:00  met       the same  yes
  2026-12-12  2026-12-12.1  02:00  met       2026-12-12.2  07:15  NOT MET   the same  yes

2026-12-12, shadow: didn't meet its expectation: arrived at 07:15, after 07:00. So its owners are told and
the night doesn't count.

The recipe on trial, daily-sales-report 1.2, has met its expectation 0 nights in a row, of 7 needed.
The latest live report is 2026-12-12.1, for the night of 2026-12-12.
The latest shadow report is 2026-12-12.2, for the night of 2026-12-12.
```

## Every team agrees, and the name moves

From a fresh start (`./demo down`), after `./demo week` the recipe on trial has met its expectation seven nights in
a row. `./demo inventory` reads the delivery log and the catalogues: what each name holds, each recipe's part, and
the teams' staging locations.

```bash
./demo inventory
```

```
The sales report: what the board sees, and what is kept beside it

  which   report        hash          made by                 came   expected  checks
  live    2026-12-10.1  3cc277e1032b  daily-sales-report 1.1  02:00  met       complete (4 checks passed), deduplicated (3 checks passed)
  shadow  2026-12-10.2  3cc277e1032b  daily-sales-report 1.2  02:00  met       complete (2 checks passed), deduplicated (1 check passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  in use: makes the live report
  daily-sales-report 1.2  in the workshop   on trial: its report goes to shadow

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    written by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  written by 1.1's enrichment-join
```

It has met its expectation, so the governor proposes publishing it. It replaces the recipe whose steps four teams
own, so it waits for all four (decision 15), and names each team's steps.

```bash
./demo propose
```

```
Proposal publish-1.2: put daily-sales-report 1.2 into use
It has met its expectation, so it can take over. It replaces the steps of every team below, so each of them
approves. Then it waits for one more night that meets its expectation. The report it made that night becomes
the live one: nothing is made again.

Evidence:
  - met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed
  - each night it made exactly the same report as the live one, and passed the same checks
  - its latest report is 2026-12-10.2 (hash 3cc277e1032b): complete (2 checks passed), deduplicated (1 check
passed)

Who has to approve:
  - intake (owns intake): not yet
  - cleaning (owns cleaning-check and cleaning-dedupe): not yet
  - enrichment (owns enrichment-customers, enrichment-check and enrichment-join): not yet
  - reporting (owns reporting-check-fields, reporting-check-duplicates and reporting-sum): not yet

Waiting for intake, cleaning, enrichment and reporting to approve.

Once approved, it changes the catalogue:
  - daily-sales-report 1.2: In use for everyone: it met its expectation in shadow, and again on the night
after every owner approved.
  - daily-sales-report 1.1: Kept in shadow as the fallback for 1.2.

And the live and shadow reports change places. As things stand:
  - the live report becomes 2026-12-10.2 (it was 2026-12-10.1)
  - the shadow report becomes 2026-12-10.1 (it was 2026-12-10.2)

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

2026-12-22 20:55:53 intake approved publish-1.2. It owns intake. Still to approve: cleaning, enrichment and
reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-10.2 (hash
3cc277e1032b): complete (2 checks passed), deduplicated (1 check passed).

2026-12-22 20:55:53 cleaning approved publish-1.2. It owns cleaning-check and cleaning-dedupe. Still to
approve: enrichment and reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-10.2 (hash
3cc277e1032b): complete (2 checks passed), deduplicated (1 check passed).

2026-12-22 20:55:53 enrichment approved publish-1.2. It owns enrichment-customers, enrichment-check and
enrichment-join. Still to approve: reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-10.2 (hash
3cc277e1032b): complete (2 checks passed), deduplicated (1 check passed).

2026-12-22 20:55:53 reporting approved publish-1.2. It owns reporting-check-fields,
reporting-check-duplicates and reporting-sum. Every owner has approved, so it takes over after the next
night's run, if that run meets its expectation.
  Evidence: met its expectation 7 nights in a row, 2026-12-04 to 2026-12-10, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-10.2 (hash
3cc277e1032b): complete (2 checks passed), deduplicated (1 check passed).
```

The next night's run meets its expectation, so the governor publishes it: the live report becomes the one the
bundle already made that night, the teams' recipe swaps into shadow as the fallback, and nothing is rebuilt.

```bash
./demo night 2026-12-12
./demo inventory
```

```
Night 2026-12-12: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
  2026-12-22 20:55:54 the governor put daily-sales-report 1.2 into use. Approved by all four owners, and
  2026-12-12's run met its expectation.
    Evidence: approved by intake, cleaning, enrichment and reporting on the evidence up to 2026-12-10; on
  2026-12-12, the night after the last approval, it made 2026-12-12.2: exactly the same report as the live one;
  it passed the same checks.
    Changed: daily-sales-report 1.2: its description, its recipe, its plan, who may see it and what is expected
  of it (change 58 in the catalogue)
    Changed: daily-sales-report 1.1: who may see it (change 59 in the catalogue)
    The live report is now 2026-12-12.2 (it was 2026-12-12.1)
    The shadow report is now 2026-12-12.1 (it was 2026-12-12.2)
    Nothing was made again: these reports already existed.

The sales report: what the board sees, and what is kept beside it

  which   report        hash          made by                 came   expected  checks
  live    2026-12-12.2  6a5e3a726963  daily-sales-report 1.2  02:00  met       complete (2 checks passed), deduplicated (1 check passed)
  shadow  2026-12-12.1  6a5e3a726963  daily-sales-report 1.1  02:00  met       complete (4 checks passed), deduplicated (3 checks passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  the fallback: its report goes to shadow
  daily-sales-report 1.2  in the catalogue  in use: makes the live report

The fallback, daily-sales-report 1.1, is kept until each kind of night has gone well without it.
Counted since 2026-12-12:

  kind of night  so far  good in a row  needed  at most  still kept for
  any night      0       0              7       30       yes
  Sunday         0       0              2       8        yes
  month end      0       0              1       4        yes
  quarter end    0       0              1       2        yes

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    written by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  written by 1.1's enrichment-join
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
Night 2026-12-13: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.

Fallen back
2026-12-22 20:55:55 you fell back from daily-sales-report 1.2. A board member questioned a figure.
  Evidence: the live report was 2026-12-13.1.
  Changed: daily-sales-report 1.1: who may see it (change 60 in the catalogue)
  Changed: daily-sales-report 1.2: who may see it and what is expected of it (change 61 in the catalogue)
  The live report is now 2026-12-13.2 (it was 2026-12-13.1)
  The shadow report is now 2026-12-13.1 (it was 2026-12-13.2)
  Nothing was made again: these reports already existed.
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
Night 2026-12-14: version 1.1 made the live report, and 1.2 made one in shadow: different.

Proposal withdraw-1.2: withdraw daily-sales-report 1.2
Its own report was wrong, so it is withdrawn with the evidence as its reason; the planner won't offer the
same plan again.

Evidence:
  - 2026-12-14: reports/daily-sales/2026-12-14/d48c0ae03620.csv was not complete, by the check in
reporting-sum-by-region
  - 2026-12-14: the live report is 2026-12-14.1, the one on trial 2026-12-14.2, 2 rows differ

Any one person approves: withdrawing protects the report.

Once approved, it changes the catalogue:
  - daily-sales-report 1.2 (in the workshop): Withdrawn: On 2026-12-14:
reports/daily-sales/2026-12-14/d48c0ae03620.csv was not complete, by the check in reporting-sum-by-region.
  - daily-sales-report 1.2: Withdrawn: On 2026-12-14: reports/daily-sales/2026-12-14/d48c0ae03620.csv was not
complete, by the check in reporting-sum-by-region.

Approve with: ./demo approve withdraw-1.2

Approving withdraw-1.2

2026-12-22 20:55:56 you withdrew daily-sales-report 1.2. Its own report was wrong, so it is withdrawn with
the evidence as its reason; the planner won't offer the same plan again.
  Evidence: 2026-12-14: reports/daily-sales/2026-12-14/d48c0ae03620.csv was not complete, by the check in
reporting-sum-by-region; 2026-12-14: the live report is 2026-12-14.1, the one on trial 2026-12-14.2, 2 rows
differ.
  Changed: daily-sales-report 1.2: whether it may be used (change 4 in the workshop)
  Changed: daily-sales-report 1.2: whether it may be used (change 62 in the catalogue)

The sales report: what the board sees, and what is kept beside it

  which  report        hash          made by                 came   expected  checks
  live   2026-12-14.1  39859d34baa8  daily-sales-report 1.1  02:00  met       complete (4 checks passed), deduplicated (3 checks passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  in use: makes the live report
  daily-sales-report 1.2  in the catalogue  withdrawn

daily-sales-report 1.2 was withdrawn: On 2026-12-14: reports/daily-sales/2026-12-14/d48c0ae03620.csv was not
complete, by the check in reporting-sum-by-region.

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.1's intake
  staging-cleaning    cleaning    written by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  written by 1.1's enrichment-join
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
2026-12-22 20:56:22 cleaning withdrew their approval of publish-1.2. We want to see the 12th's input first.
It doesn't go ahead until cleaning approves again.
  Evidence: approved at 2026-12-22 20:56, on the evidence up to 2026-12-10.

Night 2026-12-12: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.

Approving publish-1.2

2026-12-22 20:56:23 cleaning approved publish-1.2. It owns cleaning-check and cleaning-dedupe. Every owner
has approved, so it takes over after the next night's run, if that run meets its expectation.
  Evidence: met its expectation 8 nights in a row, 2026-12-04 to 2026-12-12, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-12.2 (hash
6a5e3a726963): complete (2 checks passed), deduplicated (1 check passed).

Night 2026-12-13: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
  2026-12-22 20:56:23 the governor put daily-sales-report 1.2 into use. Approved by all four owners, and
  2026-12-13's run met its expectation.
    Evidence: approved by intake, enrichment and reporting on the evidence up to 2026-12-10 and cleaning on the
  evidence up to 2026-12-12; on 2026-12-13, the night after the last approval, it made 2026-12-13.2: exactly
  the same report as the live one; it passed the same checks.
    Changed: daily-sales-report 1.2: its description, its recipe, its plan, who may see it and what is expected
  of it (change 58 in the catalogue)
    Changed: daily-sales-report 1.1: who may see it (change 59 in the catalogue)
    The live report is now 2026-12-13.2 (it was 2026-12-13.1)
    The shadow report is now 2026-12-13.1 (it was 2026-12-13.2)
    Nothing was made again: these reports already existed.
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
Night 2026-12-14: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-15: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-16: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-17: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-18: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-19: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-20: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-21: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-22: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-23: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-24: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-25: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-26: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-27: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-28: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-29: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-30: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-31: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.

The sales report: what the board sees, and what is kept beside it

  which   report        hash          made by                 came   expected  checks
  live    2026-12-31.1  d276769bbf67  daily-sales-report 1.2  02:00  met       complete (2 checks passed), deduplicated (1 check passed)
  shadow  2026-12-31.2  d276769bbf67  daily-sales-report 1.1  02:00  met       complete (4 checks passed), deduplicated (3 checks passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  the fallback: its report goes to shadow
  daily-sales-report 1.2  in the catalogue  in use: makes the live report

The fallback, daily-sales-report 1.1, is kept until each kind of night has gone well without it.
Counted since 2026-12-13:

  kind of night  so far  good in a row  needed  at most  still kept for
  any night      18      18             7       30       no, since 2026-12-20
  Sunday         2       2              2       8        no, since 2026-12-27
  month end      1       1              1       4        no, since 2026-12-31
  quarter end    1       1              1       2        no, since 2026-12-31

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    written by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  written by 1.1's enrichment-join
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
Proposal retire-1.1: retire daily-sales-report 1.1
It was kept to fall back to. Every kind of night has now gone well without it, so it can stop running beside
1.2. The reports it made are kept.

Evidence:
  - 1.2 has made the live report since 2026-12-13
  - any night: not needed since 2026-12-20, after 7 good nights in a row
  - Sunday: not needed since 2026-12-27, after 2 good Sundays in a row
  - month end: not needed since 2026-12-31, after a good month end
  - quarter end: not needed since 2026-12-31, after a good quarter end

Who has to approve:
  - intake (owns intake): not yet
  - cleaning (owns cleaning-check and cleaning-dedupe): not yet
  - enrichment (owns enrichment-customers, enrichment-check and enrichment-join): not yet
  - reporting (owns reporting-check-fields, reporting-check-duplicates and reporting-sum): not yet

Waiting for intake, cleaning, enrichment and reporting to approve.

Once approved, it changes the catalogue:
  - daily-sales-report 1.1: Retired: nothing has needed it since 2026-12-31, when the last kind of night went
well without it.

Approve with: ./demo approve retire-1.1 (as each owner in turn), or --as <owner>

Approving retire-1.1

2026-12-22 20:56:32 intake approved retire-1.1. It owns intake. Still to approve: cleaning, enrichment and
reporting.
  Evidence: 1.2 has made the live report since 2026-12-13; any night: not needed since 2026-12-20, after 7
good nights in a row; Sunday: not needed since 2026-12-27, after 2 good Sundays in a row; month end: not
needed since 2026-12-31, after a good month end; quarter end: not needed since 2026-12-31, after a good
quarter end.

2026-12-22 20:56:32 cleaning approved retire-1.1. It owns cleaning-check and cleaning-dedupe. Still to
approve: enrichment and reporting.
  Evidence: 1.2 has made the live report since 2026-12-13; any night: not needed since 2026-12-20, after 7
good nights in a row; Sunday: not needed since 2026-12-27, after 2 good Sundays in a row; month end: not
needed since 2026-12-31, after a good month end; quarter end: not needed since 2026-12-31, after a good
quarter end.

2026-12-22 20:56:32 enrichment approved retire-1.1. It owns enrichment-customers, enrichment-check and
enrichment-join. Still to approve: reporting.
  Evidence: 1.2 has made the live report since 2026-12-13; any night: not needed since 2026-12-20, after 7
good nights in a row; Sunday: not needed since 2026-12-27, after 2 good Sundays in a row; month end: not
needed since 2026-12-31, after a good month end; quarter end: not needed since 2026-12-31, after a good
quarter end.

2026-12-22 20:56:32 reporting approved retire-1.1. It owns reporting-check-fields, reporting-check-duplicates
and reporting-sum.
  Evidence: 1.2 has made the live report since 2026-12-13; any night: not needed since 2026-12-20, after 7
good nights in a row; Sunday: not needed since 2026-12-27, after 2 good Sundays in a row; month end: not
needed since 2026-12-31, after a good month end; quarter end: not needed since 2026-12-31, after a good
quarter end.

2026-12-22 20:56:32 the governor retired daily-sales-report 1.1. It was kept to fall back to. Every kind of
night has now gone well without it, so it can stop running beside 1.2. The reports it made are kept.
  Evidence: 1.2 has made the live report since 2026-12-13; any night: not needed since 2026-12-20, after 7
good nights in a row; Sunday: not needed since 2026-12-27, after 2 good Sundays in a row; month end: not
needed since 2026-12-31, after a good month end; quarter end: not needed since 2026-12-31, after a good
quarter end.
  Changed: daily-sales-report 1.1: whether it may be used (change 60 in the catalogue)

Proposal retire-staging-cleaning: retire staging-cleaning
Nothing still running writes or reads the copies cleaning kept there, so it can be retired.

Evidence:
  - no recipe still running (1.2) keeps a copy there: what cleaning did is now part of a joined step, which
keeps none

Who has to approve:
  - cleaning (owns staging-cleaning): not yet

Waiting for cleaning to approve.

Once approved, it changes the catalogue:
  - staging-cleaning: Retired: nothing still running writes or reads it. The copies already there are kept
for as long as any others.

Approve with: ./demo approve retire-staging-cleaning (as cleaning)

Proposal retire-staging-enrichment: retire staging-enrichment
Nothing still running writes or reads the copies enrichment kept there, so it can be retired.

Evidence:
  - no recipe still running (1.2) keeps a copy there: what enrichment did is now part of a joined step, which
keeps none

Who has to approve:
  - enrichment (owns staging-enrichment): not yet

Waiting for enrichment to approve.

Once approved, it changes the catalogue:
  - staging-enrichment: Retired: nothing still running writes or reads it. The copies already there are kept
for as long as any others.

Approve with: ./demo approve retire-staging-enrichment (as enrichment)

Approving retire-staging-cleaning

2026-12-22 20:56:32 cleaning approved retire-staging-cleaning. It owns staging-cleaning.
  Evidence: no recipe still running (1.2) keeps a copy there: what cleaning did is now part of a joined step,
which keeps none.

2026-12-22 20:56:32 the governor retired staging-cleaning. Nothing still running writes or reads the copies
cleaning kept there, so it can be retired.
  Evidence: no recipe still running (1.2) keeps a copy there: what cleaning did is now part of a joined step,
which keeps none.
  Changed: staging-cleaning: whether it may be used (change 61 in the catalogue)

Approving retire-staging-enrichment

2026-12-22 20:56:32 enrichment approved retire-staging-enrichment. It owns staging-enrichment.
  Evidence: no recipe still running (1.2) keeps a copy there: what enrichment did is now part of a joined
step, which keeps none.

2026-12-22 20:56:32 the governor retired staging-enrichment. Nothing still running writes or reads the copies
enrichment kept there, so it can be retired.
  Evidence: no recipe still running (1.2) keeps a copy there: what enrichment did is now part of a joined
step, which keeps none.
  Changed: staging-enrichment: whether it may be used (change 62 in the catalogue)

The sales report: what the board sees, and what is kept beside it

  which  report        hash          made by                 came   expected  checks
  live   2026-12-31.1  d276769bbf67  daily-sales-report 1.2  02:00  met       complete (2 checks passed), deduplicated (1 check passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  retired
  daily-sales-report 1.2  in the catalogue  in use: makes the live report

daily-sales-report 1.1 was retired: nothing has needed it since 2026-12-31, when the last kind of night went
well without it.

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.2's intake-land-orders
  staging-cleaning    cleaning    retired
  staging-enrichment  enrichment  retired

Decisions
  2026-12-22 20:56  intake approved publish-1.2, after the night of 2026-12-10
  2026-12-22 20:56  cleaning approved publish-1.2, after the night of 2026-12-10
  2026-12-22 20:56  enrichment approved publish-1.2, after the night of 2026-12-10
  2026-12-22 20:56  reporting approved publish-1.2, after the night of 2026-12-10
  2026-12-22 20:56  cleaning withdrew their approval of publish-1.2, after the night of 2026-12-10
  2026-12-22 20:56  cleaning approved publish-1.2, after the night of 2026-12-12
  2026-12-22 20:56  the governor put daily-sales-report 1.2 into use, after the night of 2026-12-13 (changes 58 and 59 in the catalogue)
  2026-12-22 20:56  intake approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  cleaning approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  enrichment approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  reporting approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  the governor retired daily-sales-report 1.1, after the night of 2026-12-31 (change 60 in the catalogue)
  2026-12-22 20:56  cleaning approved retire-staging-cleaning, after the night of 2026-12-31
  2026-12-22 20:56  the governor retired staging-cleaning, after the night of 2026-12-31 (change 61 in the catalogue)
  2026-12-22 20:56  enrichment approved retire-staging-enrichment, after the night of 2026-12-31
  2026-12-22 20:56  the governor retired staging-enrichment, after the night of 2026-12-31 (change 62 in the catalogue)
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
fixes it with:

  - reporting-sum-by-region 1.1, a new version of the sum, which subtracts refunds (change 63 in the
catalogue)
  - daily-sales-report 1.3, the recipe in use with that sum in it, on trial in shadow (change 4 in the
workshop)

This version is meant to give different figures, so it says where: Refunds are subtracted from sales, not
counted as sales. Columns: sales. Rule: refund = true.

Each night its report is compared with the live one. A figure that changed is fine if the rule explains all
of the change. If the rule explains only part of it, a person has to sign it off. If anything else changed,
the night doesn't meet its expectation.

Night 2027-01-11: version 1.2 made the live report, and 1.3 made one in shadow. It differs only where it
  should: 5 rows explained by refund = true.
Night 2027-01-12: version 1.2 made the live report, and 1.3 made one in shadow. It differs: 4 rows explained
  by refund = true, 1 row the rule doesn't explain, for a person to sign off.
Night 2027-01-13: version 1.2 made the live report, and 1.3 made one in shadow. It differs only where it
  should: 5 rows explained by refund = true.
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
Each night's report, as things stood at 2027-01-14 02:00

  night       live          came   expected  shadow        came   expected      compared     same checks
  ...
  2027-01-09  2027-01-09.1  02:00  met       -             -      -             -            -
  2027-01-10  2027-01-10.1  02:00  met       -             -      -             -            -
  2027-01-11  2027-01-11.1  02:00  met       2027-01-11.2  02:00  met           as intended  yes
  2027-01-12  2027-01-12.1  02:00  met       2027-01-12.2  02:00  for a person  to sign off  yes
  2027-01-13  2027-01-13.1  02:00  met       2027-01-13.2  02:00  met           as intended  yes

2027-01-12, shadow: held for a person. It differs: 4 rows explained by refund = true, 1 row the rule doesn't
explain, for a person to sign off.

The recipe on trial, daily-sales-report 1.3, has met its expectation 1 night in a row, of 3 needed.
The latest live report is 2027-01-13.1, for the night of 2027-01-13.
The latest shadow report is 2027-01-13.2, for the night of 2027-01-13.

Proposal sign-off-1.3-2027-01-12: sign off figures changed by daily-sales-report 1.3
Version 1.3 was meant to change these figures, but its rule doesn't explain all of the change. The team that
owns the report checks them by hand. Once signed off, they are kept as test cases: a later version must give
the same figures.

Evidence:
  - 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for -1433.92,
leaving -312.60

Who has to approve:
  - reporting (owns 2027-01-12's rows): not yet

Waiting for reporting to approve.

Once approved, it changes the catalogue:
  - daily-sales-report 1.3 (in the workshop): A person signed off 2027-01-12's rows.

Approve with: ./demo approve sign-off-1.3-2027-01-12 (as reporting)
```

The owner of the report's location, Reporting, checks the figures (the 312.60 left over is twice the refunds the old till wrote as `yes`, all to
customers in Scotland)
and signs them off. The rows are kept with the version (`differs.validated`), which marks it as signed off by a person, and
they are kept as test cases. The night then counts as met, and publishing is proposed to every team as before,
its evidence saying how the trial differed:

```bash
./demo approve sign-off-1.3-2027-01-12
./demo propose
```

```
Approving sign-off-1.3-2027-01-12

2026-12-22 20:56:32 reporting approved sign-off-1.3-2027-01-12. It owns 2027-01-12's rows.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.

2026-12-22 20:56:32 the governor recorded the figures signed off for daily-sales-report 1.3. Version 1.3 was
meant to change these figures, but its rule doesn't explain all of the change. The team that owns the report
checks them by hand. Once signed off, they are kept as test cases: a later version must give the same figures.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.
  Changed: daily-sales-report 1.3: where it may differ (change 5 in the workshop)

Proposal publish-1.3: put daily-sales-report 1.3 into use
It has met its expectation, so it can take over. It replaces the steps of every team below, so each of them
approves. Then it waits for one more night that meets its expectation. The report it made that night becomes
the live one: nothing is made again.

Evidence:
  - met its expectation 3 nights in a row, 2027-01-11 to 2027-01-13, of 3 needed
  - each night its report differed from the live one only where it should: 14 rows explained by its rule, and
1 signed off by a person; it passed the same checks
  - its latest report is 2027-01-13.2 (hash d7992e700349): complete (2 checks passed), deduplicated (1 check
passed)

Who has to approve:
  - intake (owns intake-land-orders): not yet
  - cleaning (owns cleaning-dedupe): not yet
  - enrichment (owns enrichment-pick-customers and enrichment-join-customers): not yet
  - reporting (owns reporting-sum-by-region): not yet

Waiting for intake, cleaning, enrichment and reporting to approve.

Once approved, it changes the catalogue:
  - daily-sales-report 1.3: In use for everyone: it met its expectation in shadow, and again on the night
after every owner approved.
  - daily-sales-report 1.2: Kept in shadow as the fallback for 1.3.

And the live and shadow reports change places. As things stand:
  - the live report becomes 2027-01-13.2 (it was 2027-01-13.1)
  - the shadow report becomes 2027-01-13.1 (it was 2027-01-13.2)

Approve with: ./demo approve publish-1.3 (as each owner in turn), or --as <owner>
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
Night 2027-01-14: version 1.2 made the live report, and 1.3 made one in shadow. It differs only where it
  should: 5 rows explained by refund = true.
  2026-12-22 20:56:33 the governor put daily-sales-report 1.3 into use. Approved by all four owners, and
  2027-01-14's run met its expectation.
    Evidence: approved by intake, cleaning, enrichment and reporting on the evidence up to 2027-01-13; on
  2027-01-14, the night after the last approval, it made 2027-01-14.2: a report that differs only where it
  should: 5 rows explained by refund = true; it passed the same checks.
    Changed: daily-sales-report 1.3: its description, its recipe, where it may differ, who may see it and what
  is expected of it (change 64 in the catalogue)
    Changed: daily-sales-report 1.2: who may see it (change 65 in the catalogue)
    The live report is now 2027-01-14.2 (it was 2027-01-14.1)
    The shadow report is now 2027-01-14.1 (it was 2027-01-14.2)
    Nothing was made again: these reports already existed.

Making the reports for 2027-01-04 to 2027-01-10 again in shadow, with the recipe now in use
  2027-01-04: 1.3 made 2027-01-04.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-05: 1.3 made 2027-01-05.2. It differs only where it should: 5 rows explained by refund = true.
  ...
```

Every night from the 4th to the 13th now has a report from 1.3 in shadow that differs from live's only where 1.3
says it should, so the governor proposes correcting the history: moving each night's live name to the report already
rebuilt. Reporting, as the location's owner, approves; nothing is built a second time:

```bash
./demo propose
./demo approve correct-2027-01-04-to-2027-01-13
```

```
Proposal correct-2027-01-04-to-2027-01-13: correct past nights, with daily-sales-report 1.3
Version 1.3 has made these past nights' reports again in shadow, and they differ only where they should. Each
night's live report becomes the corrected one, already made.

Evidence:
  - 2027-01-04: differs only where it should: 5 rows explained by refund = true
  - 2027-01-05: differs only where it should: 5 rows explained by refund = true
  - 2027-01-06: differs only where it should: 5 rows explained by refund = true
  - 2027-01-07: differs only where it should: 5 rows explained by refund = true
  - 2027-01-08: differs only where it should: 5 rows explained by refund = true
  - 2027-01-09: differs only where it should: 5 rows explained by refund = true
  - 2027-01-10: differs only where it should: 5 rows explained by refund = true
  - 2027-01-11: differs only where it should: 5 rows explained by refund = true
  - 2027-01-12: differs only where it should: 4 rows explained by refund = true, 1 row signed off by a person
  - 2027-01-13: differs only where it should: 5 rows explained by refund = true

Who has to approve:
  - reporting (owns the report's history): not yet

Waiting for reporting to approve.

...

  The live report is now 2027-01-04.2 (it was 2027-01-04.1)
  The live report is now 2027-01-05.2 (it was 2027-01-05.1)
  The live report is now 2027-01-06.2 (it was 2027-01-06.1)
  The live report is now 2027-01-07.2 (it was 2027-01-07.1)
  The live report is now 2027-01-08.2 (it was 2027-01-08.1)
  The live report is now 2027-01-09.2 (it was 2027-01-09.1)
  The live report is now 2027-01-10.2 (it was 2027-01-10.1)
  The live report is now 2027-01-11.2 (it was 2027-01-11.1)
  The live report is now 2027-01-12.2 (it was 2027-01-12.1)
  The live report is now 2027-01-13.2 (it was 2027-01-13.1)
  Nothing was made again: these reports already existed.
```

A name still shows the newest night: correcting an earlier one changes what that night's name holds, not what the
location shows now. Every row that differed on those ten nights is now kept as a test case, with both figures and
how it was explained: a later version of the report must make the same figures from the same night's orders.

```bash
./demo inventory
./demo regressions
./demo decisions --short
```

```
The sales report: what the board sees, and what is kept beside it

  which   report        hash          made by                 came   expected  checks
  live    2027-01-14.2  d8b2d8be5bef  daily-sales-report 1.3  02:00  met       complete (2 checks passed), deduplicated (1 check passed)
  shadow  2027-01-14.1  ec8767e6cdf4  daily-sales-report 1.2  02:00  met       complete (2 checks passed), deduplicated (1 check passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  retired
  daily-sales-report 1.2  in the catalogue  the fallback: its report goes to shadow
  daily-sales-report 1.3  in the catalogue  in use: makes the live report

daily-sales-report 1.1 was retired: nothing has needed it since 2026-12-31, when the last kind of night went
well without it.

Figures that changed on purpose, kept as test cases: a later version must give the same ones

  night       region      sales were  now       why it is right         accepted in
  2027-01-12  East        25436.84    24368.26  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-12  North       23356.84    22859.58  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-12  Scotland    24951.82    23205.30  a person signed it off  sign-off-1.3-2027-01-12
  2027-01-12  South West  25838.96    25108.32  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-12  Wales       20944.13    20434.47  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-04  East        26022.14    25091.56  the rule explains it    correct-2027-01-04-to-2027-01-13
  2027-01-04  North       23208.81    21137.55  the rule explains it    correct-2027-01-04-to-2027-01-13
  2027-01-04  Scotland    24632.37    23723.17  the rule explains it    correct-2027-01-04-to-2027-01-13
  ...

Decisions
  ...
  2026-12-22 20:56  reporting approved sign-off-1.3-2027-01-12, after the night of 2027-01-13
  2026-12-22 20:56  the governor recorded the figures signed off for daily-sales-report 1.3, after the night of 2027-01-13 (change 5 in the workshop)
  2026-12-22 20:56  intake approved publish-1.3, after the night of 2027-01-13
  2026-12-22 20:56  cleaning approved publish-1.3, after the night of 2027-01-13
  2026-12-22 20:56  enrichment approved publish-1.3, after the night of 2027-01-13
  2026-12-22 20:56  reporting approved publish-1.3, after the night of 2027-01-13
  2026-12-22 20:56  the governor put daily-sales-report 1.3 into use, after the night of 2027-01-14 (changes 64 and 65 in the catalogue)
  2026-12-22 20:56  reporting approved correct-2027-01-04-to-2027-01-13, after the night of 2027-01-14
  2026-12-22 20:56  the governor corrected past nights, with daily-sales-report 1.3, after the night of 2027-01-14
```

## What is in `run/`

| | |
|---|---|
| `catalogue.yaml` | The demo's catalogue, a log of changes: an `owner` aspect added with no new code (a schema and a later capability model), every team's step with its owner, contract and cost (a `cost` aspect added the same way), and the report's recipe as the teams run it; the report's location and its expectation (slice 6) |
| `problems.yaml` | What the report starts from and must reach, in the terms of the contracts, and which costs matter, in order |
| `schemas/` | The schemas the catalogue names |
| `data/` | The shops' files for a week of nights (2026-12-04 to 2026-12-10), a night with a till fault (2026-12-11), spare nights (2026-12-12 to 31), January's nights with refunds (2027-01-04 to 14; on 2027-01-12 one shop's old till writes `yes`), and the customers. Made by `scripts/make-sample-data.py <night>...` (`--till-fault` or `--till-yes` before a night), deterministic, committed |
| `demo` | Starts the app, runs nights by the teams' recipe or the plan, explains the recipe, plans the report (with the steps it fuses into one pass), shows the evidence, puts the plan on trial in shadow and shows each night's deliveries |
| `.run/` | What a running demo writes: the store (staging copies and reports), `records/runs.jsonl` (one line per run, with each step's passes and copies), `records/topology.jsonl`, `records/deliveries.jsonl` (one line per delivered report) and `records/workshop.yaml` (the workshop, where the planner's recipe goes on trial), a copy of `catalogue.yaml` and `schemas/` the governor appends to, and `records/decisions.jsonl` (approvals included) and `records/regressions.jsonl` (rows that differed on purpose). Removed by `./demo down` |

The app is `demos/pipeline/app/` (Gradle project `:pipeline-app`). It depends on the framework only; the
build fails if it depends on the pricing demo, or the pricing demo on it (`checkFrameworkDependencies`).

## Act 2, slice 0: the shops sell books

Act 2 is told by `./demo tour order`, `./demo tour accountant` and [its guide](guide-work-you-dont-run.md); the plan is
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

The suppliers are played by a program of their own (`demos/pipeline/outsiders`), which sees only what is posted to them,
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
questions are asked of it by a small Python tool using NetworkX, in `framework/present`, which knows nothing of
books. What each outcome is worked out from is in its `rests` aspect, and what each is called in
`uses.yaml`.

## Act 3, slice 0: one late file

Act 3 is told by `./demo tour network` and [its guide](guide-one-late-file.md); the plan is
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
The plan for the rest is in [docs/history/pipeline-network-plan.md](../../../docs/history/pipeline-network-plan.md).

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
