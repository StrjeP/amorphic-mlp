# The data pipeline demo: a step-by-step guide

This guide takes you through the data pipeline demo on your own machine, one step at a time. You have just taken
charge of a nightly data pipeline. Every night four teams turn the day's orders from six shops into the board's
daily sales report, one after another: Intake lands the shops' files, Cleaning removes duplicate orders,
Enrichment adds each customer's region, and Reporting sums sales by region. Each team checks the data it is handed
before trusting it, and keeps its own staging copy so it can rerun its part alone. The report is right, and it
costs eight passes over the night's orders and three staged copies.

You want it cheaper to run, with the board's report never wrong, shown by evidence night by night, and every change
agreed by the teams whose work it touches. Over six simulated weeks you will see the system:

1. run the pipeline as it is;
2. read every team's contract and name the checks that add nothing;
3. plan a shorter pipeline from those contracts, one that crosses team lines;
4. prove it in shadow, night by night, beside the one the board relies on;
5. publish it once every team has agreed, by moving the report's name to data already compared;
6. keep the old pipeline as a fallback, per cycle;
7. retire the fallback and the staging nothing uses any more;
8. take in a fix that is meant to change the figures, and correct the past with it.

Act 2, where what is expected of you rests on people outside, has [a guide of its own](partners-guide.md), and so has act 3, [one late file](network-guide.md).

Allow about 30 minutes, or five for the [narrated tour](#the-short-version-a-narrated-tour). Every output below is
real, captured from a fresh clone on 2026-12-11. The sample data is committed and the same on every machine, so
the figures, hashes and dataset ids you see will match; only the clock times of decisions (when you ran them)
differ. Nights are simulated: each one runs as if at 02:00 the morning after, with the report due by 06:00.

For the why behind it, read [the plan](history/data-pipeline-demo-plan.md) ("Intention" and "Storyboard sketch"). For the
full reference, see [the demo in detail](../pipeline-demo-env/DETAILS.md).

## Before you start

You need:

- **Java 21** on the PATH. The demo builds and runs one Spring Boot app; there is no Docker in this demo.
- **git**, **curl**, **jq** and **python3** (the demo uses Python only to count days).
- Free port **8200**. Set `APP_PORT` to use another.

Clone the repository and go to the demo's directory. Every command in this guide runs from there.

```bash
git clone https://github.com/StrjeP/amorphic-mlp.git
```

```bash
cd amorphic-mlp/pipeline-demo-env
```

From the top of the repository, `./pipeline-demo` does the same as `./demo` here: `./pipeline-demo tour`, for
example.

The first command that needs the app builds it with Gradle and starts it; that takes a minute or two the first
time.

## The short version: a narrated tour

```bash
./demo tour
```

The tour tells the eight panels in plain words, running everything in this guide and pausing at each proposal for
you to approve it with Enter, on behalf of the teams it concerns (`--no-pause` approves them all). It starts from a
fresh run, and the detail goes to `.run/tour.log`. Its first panel, and how it ends:

```text
1 · The pipeline as it is
  Starting the app (the first time, Gradle builds it) ... up
  The night of 2026-12-04: the report covers 5 regions, delivered by the teams' pipeline in 9
    steps.
  It read the whole night's orders 8 times over and staged 3 copies of them along the way.
  The board's report so far: 1 night delivered, 1 on time and passing its checks.

...

What just happened
      What served the board                        What the evidence said
  1   the teams' pipeline, 8 passes, 3 copies      the report is right, and costly
  2   4 of the 9 steps add nothing                 found from the contracts, not by a person
  3   planned: 2 passes, 1 copy                    the same report, by the contracts
  4   teams' pipeline live; the bundle in shadow   7 nights, the same report
  5   the bundle serves, 2 passes, 1 copy          approved by 4 teams, then one more night
  6   the bundle serves; the old one held          per cycle: nights, Sundays, month and quarter ends
  7   the bundle alone; 2 stagings retired         every cycle proved
  8   the fix serves; history corrected            differs only as declared, one row signed off
```

Run `./demo down` before following the rest of this guide, so you start fresh.

## 1. The pipeline as it is

Run one night, 2026-12-04, by the pipeline the teams run today:

```bash
./demo run 2026-12-04
```

```text
Building the app

Starting the app on http://localhost:8200
Up. Its log is ~/amorphic-mlp/pipeline-demo-env/.run/app.log.

Night 2026-12-04: the daily sales report, by the pipeline the teams run today
Recipe pkg:outcome/daily-sales-report@1.1, written by hand: each team's steps, the orders and the customers.

  team        step                        passes  copies  rows read  staged
  intake      intake                      1       1       2125       staging/intake/2026-12-04/orders.csv
  enrichment  enrichment-customers        0       -       400
  cleaning    cleaning-check              1       -       2125
  cleaning    cleaning-dedupe             1       1       2125       staging/cleaning/2026-12-04/orders.csv
  enrichment  enrichment-check            1       -       2065
  enrichment  enrichment-join             1       1       2065       staging/enrichment/2026-12-04/orders.csv
  reporting   reporting-check-fields      1       -       2065
  reporting   reporting-check-duplicates  1       -       2065
  reporting   reporting-sum               1       -       2065

The report, reports/daily-sales/2026-12-04/d541533ec4f7.csv:

  day         region      orders  sales
  2026-12-04  East        428     28317.48
  2026-12-04  North       403     25302.39
  2026-12-04  Scotland    434     25637.42
  2026-12-04  South West  436     25903.06
  2026-12-04  Wales       364     22448.96

What the report carries: what each step measured, on which data. Every fact travelled with the data.

  step                        condition     held  measured                                  on
  intake                      complete      yes   rows checked 2125, rows rejected 0        staging/intake/2026-12-04/orders.csv
  cleaning-check              complete      yes   rows checked 2125, rows rejected 0        staging/intake/2026-12-04/orders.csv
  cleaning-dedupe             deduplicated  yes   duplicates removed 60, rows checked 2125  staging/cleaning/2026-12-04/orders.csv
  enrichment-check            deduplicated  yes   rows checked 2065, rows rejected 0        staging/cleaning/2026-12-04/orders.csv
  reporting-check-fields      complete      yes   rows checked 2065, rows rejected 0        staging/enrichment/2026-12-04/orders.csv
  reporting-check-duplicates  deduplicated  yes   rows checked 2065, rows rejected 0        staging/enrichment/2026-12-04/orders.csv
  reporting-sum               complete      yes   orders counted 2065, rows checked 2065    reports/daily-sales/2026-12-04/d541533ec4f7.csv

Side by side: intake and enrichment-customers, since neither takes from the other.
8 passes, 3 copies.

Delivered to live as pkg:dataset/daily-sales-report?id=2026-12-04.1.
```

Read it from the teams' side. Every step is listed with the team that owns it, how many times it read the whole
night's orders (passes) and whether it staged a copy. Intake and Enrichment's customer list don't depend on each
other, so they ran side by side. The report has five regions, and it carries every quality fact measured on the way
to it: three teams checked the orders were complete, and three checked for duplicates. That is eight passes and
three copies for one report.

## 2. Which checks add nothing

Every step has a contract in the catalogue: what it needs and what it guarantees. Ask the system to read the
pipeline against them:

```bash
./demo explain
```

```text
The pipeline the teams run today, read against its steps' contracts
Recipe pkg:outcome/daily-sales-report@1.1. Each step says what it needs and what it guarantees: a check
passes the orders through and guarantees something about them; a transform makes new data.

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

Nobody had to know this. Each check that adds nothing is named with the team and step that first made its fact
true. Every team was being careful with what it could see; the contracts let the system see the whole.

## 3. A plan nobody wrote

Ask the planner for the cheapest way to the same report, from the same contracts and the costs in the catalogue
(passes first, then copies):

```bash
./demo plan
```

```text
The planner's way to the report, from the contracts and the catalogue's costs
Weighed in order: passes, then copies. Nobody wrote this plan; it is pkg:plan/daily-sales-report?hash=05698ed542ac9efa36a1845234b3a9db360b9727e2ea3c937fc70b0ca1472f8b.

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

Two passes and one copy instead of eight and three. The plan leaves the redundant checks out, and it fuses
Cleaning's duplicate removal, Enrichment's join and Reporting's sum into one bundled step: each works a row at a
time, so the orders are read once and nothing is staged between them. The bundle crosses three teams' lines; no team
could have drawn it alone.

## 4. Proved in shadow

A plan is only a plan until it has run. Put it on trial in shadow:

```bash
./demo shadow
```

```text
On trial: pkg:outcome/daily-sales-report@1.2, the planner's recipe
The planner added it to the workshop (pkg:catalogue/pipeline-workshop), private to the planner.
Widened to shadow by hand: from now on it runs beside the published recipe every night, on the same input, and
delivers its report to the shadow name of pkg:location/sales-report. Live is untouched.

Its expectation: the published one's (complete and deduplicated, chase at 06:00, give up at 07:00), plus a
report matching live's 7 nights in a row. Met, it counts towards promotion; breached, the owners are told and
it stops counting (hold).
```

Now run the nights up to 2026-12-12. Each night both pipelines run on the same orders; the board's report comes
from the teams' pipeline (live), and the planner's goes to the same name in a shadow environment, which nothing
reads:

```bash
./demo nights 2026-12-05 2026-12-12
```

```text
Night 2026-12-05: live 2026-12-05.1 by daily-sales-report@1.1, shadow 2026-12-05.2 by daily-sales-report@1.2:
  the same report.
Night 2026-12-06: live 2026-12-06.1 by daily-sales-report@1.1, shadow 2026-12-06.2 by daily-sales-report@1.2:
  the same report.
Night 2026-12-07: live 2026-12-07.1 by daily-sales-report@1.1, shadow 2026-12-07.2 by daily-sales-report@1.2:
  the same report.
Night 2026-12-08: live 2026-12-08.1 by daily-sales-report@1.1, shadow 2026-12-08.2 by daily-sales-report@1.2:
  the same report.
Night 2026-12-09: live 2026-12-09.1 by daily-sales-report@1.1, shadow 2026-12-09.2 by daily-sales-report@1.2:
  the same report.
Night 2026-12-10: live 2026-12-10.1 by daily-sales-report@1.1, shadow 2026-12-10.2 by daily-sales-report@1.2:
  the same report.
Night 2026-12-11: stopped, nothing delivered. step 'intake': 3 row(s) of norwich.csv fail the field check;
  the first, row 82: a field is missing
Night 2026-12-12: live 2026-12-12.1 by daily-sales-report@1.1, shadow 2026-12-12.2 by daily-sales-report@1.2:
  the same report.
```

On 2026-12-11 a till left the amount off a few orders. Intake's field check stopped the run, so nothing was
delivered that night: a missing report, not a wrong one. Every other night the two reports were the same. See how
each side fared against its expectation:

```bash
./demo deliveries
```

```text
Deliveries to pkg:location/sales-report, as they stand at 2026-12-13 02:00

  night       live          landed  verdict  shadow        landed  verdict  report    facts match
  2026-12-04  2026-12-04.1  02:00   met      -             -       -        -         -
  2026-12-05  2026-12-05.1  02:00   met      2026-12-05.2  02:00   met      the same  yes
  2026-12-06  2026-12-06.1  02:00   met      2026-12-06.2  02:00   met      the same  yes
  2026-12-07  2026-12-07.1  02:00   met      2026-12-07.2  02:00   met      the same  yes
  2026-12-08  2026-12-08.1  02:00   met      2026-12-08.2  02:00   met      the same  yes
  2026-12-09  2026-12-09.1  02:00   met      2026-12-09.2  02:00   met      the same  yes
  2026-12-10  2026-12-10.1  02:00   met      2026-12-10.2  02:00   met      the same  yes
  2026-12-12  2026-12-12.1  02:00   met      2026-12-12.2  02:00   met      the same  yes

The recipe on trial, daily-sales-report@1.2, met its expectation 7 nights in a row, of 7 needed: its happy
path is promote, to propose publishing it.
The live name shows pkg:dataset/daily-sales-report?id=2026-12-12.1 (night 2026-12-12).
The shadow name shows pkg:dataset/daily-sales-report?id=2026-12-12.2 (night 2026-12-12).
```

Same hash, same report, and the same quality facts, seven nights in a row.

## 5. Every team agrees, and the name moves

The trial has met its expectation, so its happy path is to propose publishing it:

```bash
./demo propose
```

```text
Proposal publish-1.2: publish daily-sales-report@1.2
Its happy path: promote. It replaces the steps of every team below, so each team approves; then it waits for
one more night that meets its expectation. Publishing makes the live name show the report it already
delivered.

Evidence:
  - met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed
  - each night the same report as live's, by hash, and the quality facts matching
  - on 2026-12-12 it delivered pkg:dataset/daily-sales-report?id=2026-12-12.2, hash 6a5e3a726963, carrying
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
  - live shows 2026-12-12.2 (was 2026-12-12.1)
  - shadow shows 2026-12-12.1 (was 2026-12-12.2)

Approve with: ./demo approve publish-1.2 (as each owner in turn), or --as <owner>
```

The bundle replaces steps owned by all four teams, so the proposal waits for each of them. In the demo you stand in
for each team; `./demo approve` asks each in turn (or name one with `--as`):

```bash
./demo approve publish-1.2
```

```text
Approving publish-1.2

2026-12-11 09:06:26 intake: approval publish-1.2. Approved as intake, the owner of intake. Still to approve:
cleaning, enrichment and reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-12 it delivered
pkg:dataset/daily-sales-report?id=2026-12-12.2, hash 6a5e3a726963, carrying complete held (2 facts),
deduplicated held (1 fact).

...

2026-12-11 09:06:26 reporting: approval publish-1.2. Approved as reporting, the owner of
reporting-check-fields, reporting-check-duplicates and reporting-sum. Every owner has approved: it publishes
after the next night's run, if that run meets its expectation (decision 26).
  Evidence: met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-12 it delivered
pkg:dataset/daily-sales-report?id=2026-12-12.2, hash 6a5e3a726963, carrying complete held (2 facts),
deduplicated held (1 fact).
```

Each approval is recorded with the evidence that team saw. With all four in, publishing still waits for one more
night that meets the expectation. Make that night go wrong: the planner's run starts late, at 07:15, after the
07:00 give-up time:

```bash
./demo night 2026-12-13 --shadow-late
```

```text
Night 2026-12-13: live 2026-12-13.1 by daily-sales-report@1.1, shadow 2026-12-13.2 by daily-sales-report@1.2,
  its run started late, at 07:15: the same report.
  2026-12-11 09:06:26 governor: wait-stopped publish-1.2. 2026-12-13's run didn't meet its expectation, so the
  wait stops. The approvals stay, marked as given on earlier evidence: each owner approves again.
    Evidence: 2026-12-13: arrived at 07:15, after 07:00.
```

At 07:00 there was still no report from it: a breach found by the absence of a report, not by an error. The
wait stops, and the board's report, delivered on
time by the teams' pipeline, is untouched. The teams approve again, on the evidence they now have, and the next
night ends the wait:

```bash
./demo approve publish-1.2
```

```bash
./demo night 2026-12-14
```

```text
Night 2026-12-14: live 2026-12-14.1 by daily-sales-report@1.1, shadow 2026-12-14.2 by daily-sales-report@1.2:
  the same report.
  2026-12-11 09:06:27 governor: publish daily-sales-report@1.2. Approved by all four owners, and 2026-12-14's
  run met its expectation, ending the wait.
    Evidence: approved by intake, cleaning, enrichment and reporting on the evidence up to 2026-12-13; on
  2026-12-14, the night after the last approval, it delivered pkg:dataset/daily-sales-report?id=2026-12-14.2:
  the same report as live's, the quality facts matching.
    Changed: pkg:catalogue/pipeline change 58: pkg:outcome/daily-sales-report@1.2, about and recipe and plan
  and visibility and expectation
    Changed: pkg:catalogue/pipeline change 59: pkg:outcome/daily-sales-report@1.1, visibility
    Moved: live now shows 2026-12-14.2 (was 2026-12-14.1)
    Moved: shadow now shows 2026-12-14.1 (was 2026-12-14.2)
    Rebuilt: nothing: the names show reports already made.
```

Publishing moved the report's live name to the data the planner's pipeline had already built and the governor had
already compared. Nothing was recomputed: what went live is exactly what was proved.

## 6. The old pipeline as a fallback

The teams' pipeline doesn't stop: it now delivers to shadow, still compared night by night, and falling back would
be the same move in reverse. It is held per cycle: until enough ordinary nights, Sundays, a month end and a quarter
end have run clean without it (the counts are shortened for the demo). Run to the end of the year's last full week:

```bash
./demo nights 2026-12-15 2026-12-27
```

```text
Night 2026-12-15: live 2026-12-15.1 by daily-sales-report@1.2, shadow 2026-12-15.2 by daily-sales-report@1.1:
  the same report.
Night 2026-12-16: live 2026-12-16.1 by daily-sales-report@1.2, shadow 2026-12-16.2 by daily-sales-report@1.1:
  the same report.
Night 2026-12-17: live 2026-12-17.1 by daily-sales-report@1.2, shadow 2026-12-17.2 by daily-sales-report@1.1:
  the same report.
Night 2026-12-18: live 2026-12-18.1 by daily-sales-report@1.2, shadow 2026-12-18.2 by daily-sales-report@1.1:
  the same report.
...
Night 2026-12-25: live 2026-12-25.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't
  held on this night.
Night 2026-12-26: live 2026-12-26.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't
  held on this night.
Night 2026-12-27: live 2026-12-27.1 by daily-sales-report@1.2, shadow 2026-12-27.2 by daily-sales-report@1.1:
  the same report.
```

On nights no cycle still needs it, the fallback doesn't run at all. What the report's location holds now:

```bash
./demo inventory
```

```text
What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2026-12-27.1  cf2c69c86d5c  daily-sales-report@1.2  02:00   2026-12-27, met  complete held (2 facts), deduplicated held (1 fact)
  shadow  2026-12-27.2  cf2c69c86d5c  daily-sales-report@1.1  02:00   2026-12-27, met  complete held (4 facts), deduplicated held (3 facts)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  the fallback, delivers to shadow
  daily-sales-report@1.2  pkg:catalogue/pipeline  serving, delivers to live

The fallback, daily-sales-report@1.1, held per cycle since 2026-12-14:

  cycle        runs  clean in a row  needed  ceiling  held
  daily        13    13              7       30       let go on 2026-12-21
  weekly       2     2               2       8        let go on 2026-12-27
  month-end    0     0               1       4        yes
  quarter-end  0     0               1       2        yes

The teams' staging:

  staging-intake      intake      staged by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    staged by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  staged by 1.1's enrichment-join
```


## 7. The fallback and the staging retired

Run to the end of the month, which is also the end of the quarter:

```bash
./demo nights 2026-12-28 2026-12-31
```

```text
Night 2026-12-28: live 2026-12-28.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't
  held on this night.
Night 2026-12-29: live 2026-12-29.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't
  held on this night.
Night 2026-12-30: live 2026-12-30.1 by daily-sales-report@1.2; the fallback, daily-sales-report@1.1, isn't
  held on this night.
Night 2026-12-31: live 2026-12-31.1 by daily-sales-report@1.2, shadow 2026-12-31.2 by daily-sales-report@1.1:
  the same report.
```

```bash
./demo propose
```

```text
Proposal retire-1.1: retire daily-sales-report@1.1
Its fallback period has ended: every cycle the report has was proved without it, so it stops running beside
1.2. Its reports stay in the delivery log.

Evidence:
  - 1.2 has served since 2026-12-14
  - daily: let go on 2026-12-21, after 7 clean nights in a row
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
```

Every cycle has been proved without the fallback, so retiring it goes to the teams that own it:

```bash
./demo approve retire-1.1
```

```text
Approving retire-1.1

...

2026-12-11 09:06:30 governor: retire daily-sales-report@1.1. Its fallback period has ended: every cycle the
report has was proved without it, so it stops running beside 1.2. Its reports stay in the delivery log.
  Evidence: 1.2 has served since 2026-12-14; daily: let go on 2026-12-21, after 7 clean nights in a row;
weekly: let go on 2026-12-27, after 2 clean week ends in a row; month-end: let go on 2026-12-31, after a
clean month end; quarter-end: let go on 2026-12-31, after a clean quarter end.
  Changed: pkg:catalogue/pipeline change 60: pkg:outcome/daily-sales-report@1.1, lifecycle
  Rebuilt: nothing.
```

Two teams' staging locations are now written by nothing still running, so retiring each goes to its owner:

```bash
./demo approve retire-staging-cleaning
```

```text
Approving retire-staging-cleaning

2026-12-11 09:06:30 cleaning: approval retire-staging-cleaning. Approved as cleaning, the owner of
staging-cleaning.
  Evidence: no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now,
staging nothing.

2026-12-11 09:06:30 governor: retire staging-cleaning. Nothing still running writes or reads the staging
copies cleaning made, so the location is retired.
  Evidence: no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now,
staging nothing.
  Changed: pkg:catalogue/pipeline change 61: pkg:location/staging-cleaning, lifecycle
  Rebuilt: nothing.
```

```bash
./demo approve retire-staging-enrichment
```

Intake's staging stays: the planner's pipeline reads from it. The teams still own their logic; it runs inside the
bundle, under their contracts.

## 8. A fix that is meant to differ

In January the tills start sending refunds in the same files as sales. Run a week:

```bash
./demo nights 2027-01-04 2027-01-10
```

```text
Night 2027-01-04: live 2027-01-04.1 by daily-sales-report@1.2.
Night 2027-01-05: live 2027-01-05.1 by daily-sales-report@1.2.
...
Night 2027-01-10: live 2027-01-10.1 by daily-sales-report@1.2.
```

Every check passes, since a refund looks like any other order. Then Reporting finds its sum counts a refund as a
sale: every region's sales are too high. Its fix is meant to change the report, so "the same report" is the wrong
test. Instead, the fix says where it differs:

```bash
./demo fix
```

```text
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
```

Run three nights with the fix on trial:

```bash
./demo nights 2027-01-11 2027-01-13
```

```text
Night 2027-01-11: live 2027-01-11.1 by daily-sales-report@1.2, shadow 2027-01-11.2 by daily-sales-report@1.3;
  the report differs as declared: 5 rows expected (refund = true accounts for them).
Night 2027-01-12: live 2027-01-12.1 by daily-sales-report@1.2, shadow 2027-01-12.2 by daily-sales-report@1.3;
  the report differs: 4 rows expected (refund = true accounts for them), 1 row the rule doesn't account for: to
  sign off.
Night 2027-01-13: live 2027-01-13.1 by daily-sales-report@1.2, shadow 2027-01-13.2 by daily-sales-report@1.3;
  the report differs as declared: 5 rows expected (refund = true accounts for them).
```

```bash
./demo deliveries
```

```text
...
  2027-01-11  2027-01-11.1  02:00   met      2027-01-11.2  02:00   met       as declared  yes
  2027-01-12  2027-01-12.1  02:00   met      2027-01-12.2  02:00   held      to sign off  yes
  2027-01-13  2027-01-13.1  02:00   met      2027-01-13.2  02:00   met       as declared  yes

2026-12-13, shadow: breached, arrived at 07:15, after 07:00. Unhappy path: tell-owners, hold.

2027-01-12, shadow: held, differs: 4 rows expected (refund = true accounts for them), 1 row the rule doesn't
account for: to sign off.

The recipe on trial, daily-sales-report@1.3, met its expectation 1 night in a row, of 3 needed.
The live name shows pkg:dataset/daily-sales-report?id=2027-01-13.1 (night 2027-01-13).
The shadow name shows pkg:dataset/daily-sales-report?id=2027-01-13.2 (night 2027-01-13).
```

On 2027-01-12 one shop's old till wrote `yes` for a refund. The fix counts it, as it should, but the rule
`refund = true` doesn't account for it, so that night is held for a person:

```bash
./demo propose
```

```text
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

The 312.60 left over is twice the refunds the old till wrote as `yes`, all to customers in Scotland. Reporting, the
owner of the report's location, signs it off:

```bash
./demo approve sign-off-1.3-2027-01-12
```

```text
Approving sign-off-1.3-2027-01-12

2026-12-11 09:06:32 reporting: approval sign-off-1.3-2027-01-12. Approved as reporting, the owner of
2027-01-12's rows.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.

2026-12-11 09:06:32 governor: sign-off daily-sales-report@1.3. Rows 1.3 says may differ, where its rule
doesn't account for the difference. The location's owner checks the figures; signed off, the rows are kept
with the version, which is then validated by hand, and they join the regression cases.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.
  Changed: pkg:catalogue/pipeline-workshop change 5: pkg:outcome/daily-sales-report@1.3, differs
  Rebuilt: nothing.
```

The fix is now validated by hand, and publishing it goes to every team as before. Approve it, and run the night
after:

```bash
./demo approve publish-1.3
```

```bash
./demo night 2027-01-14
```

```text
Night 2027-01-14: live 2027-01-14.1 by daily-sales-report@1.2, shadow 2027-01-14.2 by daily-sales-report@1.3;
  the report differs as declared: 5 rows expected (refund = true accounts for them).
  2026-12-11 09:06:33 governor: publish daily-sales-report@1.3. Approved by all four owners, and 2027-01-14's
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
```

The first week of January went to the board with refunds counted as sales. Rebuild those nights once, with the
fix, into shadow, each compared with what the board was given:

```bash
./demo replay 2027-01-04 2027-01-10
```

```text
Rebuilding 2027-01-04 to 2027-01-10 with the recipe serving, into shadow
  2027-01-04: shadow 2027-01-04.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  2027-01-05: shadow 2027-01-05.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  2027-01-06: shadow 2027-01-06.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  2027-01-07: shadow 2027-01-07.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  2027-01-08: shadow 2027-01-08.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  2027-01-09: shadow 2027-01-09.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
  2027-01-10: shadow 2027-01-10.2 by daily-sales-report@1.3; the report differs as declared: 5 rows
    expected (refund = true accounts for them).
```

Every night from the 4th to the 13th now has a report from the fix that differs from the board's only as the fix
declares. The governor proposes correcting the history by moving each night's live name; Reporting approves:

```bash
./demo approve correct-2027-01-04-to-2027-01-13
```

```text
...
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

Nothing was built a second time. Every row that differed on those nights is now a regression case: a later
version must make the same figures from the same nights' orders.

```bash
./demo regressions
```

```text
Regression cases: rows that differed on purpose, which a later version must make the same

  night       region      sales was  now       explained   by
  2027-01-12  East        25436.84   24368.26  expected    sign-off-1.3-2027-01-12
  2027-01-12  North       23356.84   22859.58  expected    sign-off-1.3-2027-01-12
  2027-01-12  Scotland    24951.82   23205.30  signed off  sign-off-1.3-2027-01-12
  2027-01-12  South West  25838.96   25108.32  expected    sign-off-1.3-2027-01-12
  2027-01-12  Wales       20944.13   20434.47  expected    sign-off-1.3-2027-01-12
  2027-01-04  East        26022.14   25091.56  expected    correct-2027-01-04-to-2027-01-13
  2027-01-04  North       23208.81   21137.55  expected    correct-2027-01-04-to-2027-01-13
...
```

```bash
./demo inventory
```

```text
What pkg:location/sales-report holds

  name    shows         hash          made by                 landed  night            quality
  live    2027-01-14.2  d8b2d8be5bef  daily-sales-report@1.3  02:00   2027-01-14, met  complete held (2 facts), deduplicated held (1 fact)
  shadow  2027-01-14.1  ec8767e6cdf4  daily-sales-report@1.2  02:00   2027-01-14, met  complete held (2 facts), deduplicated held (1 fact)

The recipes for the report:

  daily-sales-report@1.0  pkg:catalogue/pipeline  everyone
  daily-sales-report@1.1  pkg:catalogue/pipeline  retired
  daily-sales-report@1.2  pkg:catalogue/pipeline  the fallback, delivers to shadow
  daily-sales-report@1.3  pkg:catalogue/pipeline  serving, delivers to live

daily-sales-report@1.1 was retired: its fallback period ended on 2026-12-31, every cycle proved without it.

The fallback, daily-sales-report@1.2, held per cycle since 2027-01-14:

  cycle        runs  clean in a row  needed  ceiling  held
  daily        0     0               7       30       yes
  weekly       0     0               2       8        yes
  month-end    0     0               1       4        yes
  quarter-end  0     0               1       2        yes

The teams' staging:

  staging-intake      intake      staged by 1.2's intake-land-orders, 1.3's intake-land-orders
  staging-cleaning    cleaning    retired
  staging-enrichment  enrichment  retired
```

The fix serves, the planner's pipeline is held as its fallback, and a name still shows the newest night: correcting
an earlier night changes what that night holds, not what the board sees today.

## Every decision, on record

```bash
./demo decisions --short
```

```text
Decisions
  2026-12-11 09:06  intake  approval publish-1.2, on 2026-12-12
  2026-12-11 09:06  cleaning  approval publish-1.2, on 2026-12-12
  2026-12-11 09:06  enrichment  approval publish-1.2, on 2026-12-12
  2026-12-11 09:06  reporting  approval publish-1.2, on 2026-12-12
  2026-12-11 09:06  governor  wait-stopped publish-1.2, on 2026-12-13
  2026-12-11 09:06  intake  approval publish-1.2, on 2026-12-13
  2026-12-11 09:06  cleaning  approval publish-1.2, on 2026-12-13
  2026-12-11 09:06  enrichment  approval publish-1.2, on 2026-12-13
  2026-12-11 09:06  reporting  approval publish-1.2, on 2026-12-13
  2026-12-11 09:06  governor  publish daily-sales-report@1.2, on 2026-12-14: catalogue 58, 59; names moved, nothing rebuilt
  2026-12-11 09:06  intake  approval retire-1.1, on 2026-12-31
  2026-12-11 09:06  cleaning  approval retire-1.1, on 2026-12-31
  2026-12-11 09:06  enrichment  approval retire-1.1, on 2026-12-31
  2026-12-11 09:06  reporting  approval retire-1.1, on 2026-12-31
  2026-12-11 09:06  governor  retire daily-sales-report@1.1, on 2026-12-31: catalogue 60
  2026-12-11 09:06  cleaning  approval retire-staging-cleaning, on 2026-12-31
  2026-12-11 09:06  governor  retire staging-cleaning, on 2026-12-31: catalogue 61
  2026-12-11 09:06  enrichment  approval retire-staging-enrichment, on 2026-12-31
  2026-12-11 09:06  governor  retire staging-enrichment, on 2026-12-31: catalogue 62
  2026-12-11 09:06  reporting  approval sign-off-1.3-2027-01-12, on 2027-01-13
  2026-12-11 09:06  governor  sign-off daily-sales-report@1.3, on 2027-01-13: catalogue 5
  2026-12-11 09:06  intake  approval publish-1.3, on 2027-01-13
  2026-12-11 09:06  cleaning  approval publish-1.3, on 2027-01-13
  2026-12-11 09:06  enrichment  approval publish-1.3, on 2027-01-13
  2026-12-11 09:06  reporting  approval publish-1.3, on 2027-01-13
  2026-12-11 09:06  governor  publish daily-sales-report@1.3, on 2027-01-14: catalogue 64, 65; names moved, nothing rebuilt
  2026-12-11 09:06  reporting  approval correct-2027-01-04-to-2027-01-13, on 2027-01-14
  2026-12-11 09:06  governor  correct daily-sales-report@1.3, on 2027-01-14; names moved, nothing rebuilt
```

`./demo decisions` shows each one in full, with the evidence it rested on, the catalogue changes it made and the
names it moved.

## Things to try

- `./demo fallback "why"` falls back at once, with no proposal: the live name moves to the fallback's report and
  the recipe that was serving goes back on trial.
- `./demo withdraw-approval publish-1.2 --as cleaning "why"`, during a wait, withdraws one team's approval with its
  cause and stops the wait.
- `./demo night <night> --fault-in-pass` makes the fused pass lose its last order: the quality facts catch it, and
  the governor proposes withdrawing the trial.
- `./demo run-plan 2026-12-10` runs the planner's plan on its own; `./demo evidence` compares what runs did with
  what the catalogue says they cost.

## When you're done

```bash
./demo down
```

```text
Stopped, and the run's records removed.
```

