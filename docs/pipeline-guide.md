# The data pipeline demo: a step-by-step guide

This guide takes you through the data pipeline demo on your own machine, one step at a time. If you haven't seen the
demo yet, start with [its short page](../pipeline-demo-env/README.md), which takes under five minutes to read.

You have just taken charge of a job that runs every night. Four teams, one after another, turn the day's orders from
six shops into a sales report for the board. Intake collects the shops' files, Cleaning takes out orders that were
sent twice, Enrichment adds each customer's region, and Reporting adds up the sales in each region. Each team checks
what it is handed before trusting it, and three of them keep a copy, so they can do their part again. The report is
right, but on the way the night's orders are read eight times and copied three times.

You want it cheaper to run. The board's report must never be wrong, which has to be shown night by night, and every
change must be agreed by the teams whose work it touches. Over six simulated weeks you will:

1. run the pipeline as it is;
2. see which checks add nothing;
3. see a shorter way, which the system works out for itself;
4. run it beside the old one, night by night, and compare the two reports;
5. let it make the board's report, once every team has agreed;
6. keep the old pipeline for a while, just in case;
7. switch the old one off, with the copies nothing uses any more;
8. take in a fix that is meant to change the figures, and correct the past with it.

Two more stories about the same shops have guides of their own: [Work you don't run](partners-guide.md), about
depending on people outside, and [One late file](network-guide.md).

Allow about 30 minutes, or five for the [narrated tour](#the-short-version-a-narrated-tour). Every output below is
real, captured from a fresh clone on 2026-12-22. The sample data is the same on every machine, so the figures you see
will match. Only the times that say when you ran something will differ. Nights are simulated: each one runs as if at
02:00 the morning after, and the report is due by 06:00.

For why it works this way, read [the article](articles/reshaping-the-pipeline.md). To look something up, see
[the demo in detail](../pipeline-demo-env/DETAILS.md).

## Words you will see in the output

The commands print more than the tour does, and use some words of their own. You don't need to learn these now: come
back when you meet one.

| Word | What it means here |
|---|---|
| **pass** | One reading of the whole night's orders |
| **staged** | Kept as a copy. A team's **staging** is the place it keeps its copies |
| **dedupe**, **deduplicated** | Taking out orders that were sent twice; having none left |
| **join** | Adding each customer's region to their orders |
| **contract** | What a step says it needs and what it guarantees |
| **catalogue** | The list of every step and version there is, with their contracts |
| **recipe** | The list of steps that makes the report. `daily-sales-report@1.1` is the teams' recipe, and `@1.2` is the shorter one |
| **bundle** | Several steps done together, in one pass |
| **live**, **shadow** | The report the board reads; the one that is only compared |
| **expectation** | What a report must be, and by when. **Met** or not; **breached** means it was not met in time |
| **facts** | What the checks found out about the data, which travel with it to the report |
| **hash** | A short fingerprint of a file. Two files with the same hash are the same |
| **happy path**, **unhappy path** | What happens when an expectation is met, and when it isn't |
| **fallback** | The old recipe, kept ready in case it is needed |
| **cycle** | A kind of night: ordinary (`daily`), Sunday (`weekly`), month end or quarter end |
| **governor** | The part of the system that reads the evidence and proposes each change. A person approves it |
| `pkg:...` | An address: the full name of one thing, such as one version of a recipe or one night's report |

## Before you start

You need:

- **Java 21** on the PATH. The demo builds and runs one app. It doesn't need Docker.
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

The tour runs everything in this guide and tells it in plain words. It stops at each proposal, for you to approve it
with Enter as the teams it concerns (`--no-pause` approves them all). It starts from a fresh run, and the full output
goes to `.run/tour.log`. Its first panel, and how it ends:

```text
1 · The pipeline as it is
  Starting the app (the first time, Gradle builds it) ... up
  The night of 2026-12-04: the report is made, for 5 regions, in 9 steps.
  On the way, the whole night's orders were read 8 times and copied 3 times.
  The board's report so far: 1 night delivered, 1 on time and passing its checks.

...

What just happened
      What made the board's report                 What the evidence said
  1   the teams' pipeline: 8 readings, 3 copies    the report is right, and costly
  2   4 of the 9 steps add nothing                 found from the contracts, not by a person
  3   planned: 2 readings, 1 copy                  the same report, by the contracts
  4   the old one; the new one compared            7 nights, the same report
  5   the new one: 2 readings, 1 copy              approved by 4 teams, then one more night
  6   the new one; the old one kept                nights and Sundays have gone well without it
  7   the new one alone; 2 copies fewer            month and quarter ends went well too
  8   the fixed one; the past corrected            only refunds differ; a person checked one row
```

Run `./demo down` before following the rest of this guide, so you start fresh.

## 1. The pipeline as it is

Run one night, 2026-12-04, with the pipeline the teams use today:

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

The first table has a line for each step: the team that owns it, how many times it read the whole night's orders
(`passes`), and whether it kept a copy (`copies`). The report itself is next, with five regions.

The last table shows what each check found out, and all of it travels with the report. Look at how often the same thing
is checked: three teams made sure that nothing was missing (`complete`), and three that no order was there twice
(`deduplicated`). That is eight readings and three copies for one report.

## 2. Which checks add nothing

Every step has a contract, which says what it needs and what it guarantees. The system can go through the pipeline and
see which steps guarantee something new:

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

Take the first of the four. Cleaning checks that nothing is missing from the orders (`complete`), but Intake has
already made sure of that. The other three are the same, and each names the team and the step that got there first.
Nobody had to ask the four teams. Each was being careful with what it could see, and the contracts let the system see
the whole.

## 3. A shorter way

The planner is the part of the system that works out a way to reach a goal. Ask it for the cheapest way to the same
report: as few passes as it can, and then as few copies:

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

Two passes and one copy, instead of eight and three. The plan leaves out the checks that add nothing. It also joins
three steps into one, the bundle: taking out repeats, adding regions and adding up each deal with one order at a time,
so each order can be read once and go straight through all three. The bundle crosses the lines between three teams, so
no team could have drawn it alone.

## 4. Side by side

A plan is only a plan until it has run. Put it on trial, where it runs every night but is only compared:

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

Now run the nights up to 2026-12-12. Each night both pipelines run on the same orders. The board gets the report from
the teams' pipeline, `live`. The planner's report is kept in `shadow`, and nobody relies on it:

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

On 2026-12-11 a till left the amount off a few orders. (This was planted.) Intake's check stopped both pipelines, so
there was no report that night, which is better than a wrong one. Every other night the two reports were the same. Now
see whether each report met its expectation:

```bash
./demo deliveries
```

```text
Deliveries to pkg:location/sales-report, as they stand at 2026-12-22 18:38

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

The two columns to look at are `verdict`, which says whether the report was right and on time, and `report`, which says
whether the two were the same. Seven nights in a row, they were.

## 5. Every team agrees

That is enough for the governor to propose that the new pipeline takes over, which is called publishing it:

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

A proposal says what it would do, the evidence for it, who must approve it, and exactly what it would change. This one
replaces steps owned by all four teams, so it waits for all four. In the demo you play each of them. `./demo approve`
approves as each in turn, or as one team with `--as`:

```bash
./demo approve publish-1.2
```

```text
Approving publish-1.2

2026-12-22 18:38:31 intake: approval publish-1.2. Approved as intake, the owner of intake. Still to approve:
cleaning, enrichment and reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-12 it delivered
pkg:dataset/daily-sales-report?id=2026-12-12.2, hash 6a5e3a726963, carrying complete held (2 facts),
deduplicated held (1 fact).

...

2026-12-22 18:38:31 reporting: approval publish-1.2. Approved as reporting, the owner of
reporting-check-fields, reporting-check-duplicates and reporting-sum. Every owner has approved: it publishes
after the next night's run, if that run meets its expectation (decision 26).
  Evidence: met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed; each night the same
report as live's, by hash, and the quality facts matching; on 2026-12-12 it delivered
pkg:dataset/daily-sales-report?id=2026-12-12.2, hash 6a5e3a726963, carrying complete held (2 facts),
deduplicated held (1 fact).
```

Each approval is recorded with the evidence that team was shown. All four have approved, but one more night still has
to go well. Make that night go wrong. The new pipeline starts at 07:15, and its report is given up on at 07:00:

```bash
./demo night 2026-12-13 --shadow-late
```

```text
Night 2026-12-13: live 2026-12-13.1 by daily-sales-report@1.1, shadow 2026-12-13.2 by daily-sales-report@1.2,
  its run started late, at 07:15: the same report.
  2026-12-22 18:38:31 governor: wait-stopped publish-1.2. 2026-12-13's run didn't meet its expectation, so the
  wait stops. The approvals stay, marked as given on earlier evidence: each owner approves again.
    Evidence: 2026-12-13: arrived at 07:15, after 07:00.
```

Nothing had failed. The report just wasn't there at 07:00, and it is noticed because it was expected. The board had its
report on time all the same, from the teams' pipeline. The approvals were given before this happened, so the teams are
asked again. Approve, and run the next night:

```bash
./demo approve publish-1.2
```

```bash
./demo night 2026-12-14
```

```text
Night 2026-12-14: live 2026-12-14.1 by daily-sales-report@1.1, shadow 2026-12-14.2 by daily-sales-report@1.2:
  the same report.
  2026-12-22 18:38:32 governor: publish daily-sales-report@1.2. Approved by all four owners, and 2026-12-14's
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

The new pipeline now makes the board's report. Look at the last three lines. `live` is a name that points to a report,
and now it points to the one the new pipeline had already made and the governor had already compared. Nothing was made
again, so the board got exactly what was shown to be right.

## 6. The old pipeline, just in case

The teams' pipeline doesn't stop yet. The two have changed places: now the old one runs in shadow and is compared, and
going back to it would be the same small move the other way. That makes it the fallback.

One good week isn't enough to let it go, because a Sunday, a month end or a quarter end can each be different. So it is
kept until enough of each have gone well without it. (The numbers are small, to keep the demo short.) Run to the end of
the year's last full week:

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

On a night when the fallback isn't needed, it doesn't run at all. See where things stand:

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

The middle table is the one to read. Ordinary nights and Sundays have gone well often enough, so the fallback has been
let go for those. A month end and a quarter end haven't come yet, so it is still held for them.

## 7. Switched off

Run to the end of the month, which is also the end of the quarter, and see what the governor proposes:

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

Every kind of night has now gone well without the old pipeline, so it can be switched off, which is called retiring it.
The four teams own it, so they decide:

```bash
./demo approve retire-1.1
```

```text
Approving retire-1.1

...

2026-12-22 18:38:36 governor: retire daily-sales-report@1.1. Its fallback period has ended: every cycle the
report has was proved without it, so it stops running beside 1.2. Its reports stay in the delivery log.
  Evidence: 1.2 has served since 2026-12-14; daily: let go on 2026-12-21, after 7 clean nights in a row;
weekly: let go on 2026-12-27, after 2 clean week ends in a row; month-end: let go on 2026-12-31, after a
clean month end; quarter-end: let go on 2026-12-31, after a clean quarter end.
  Changed: pkg:catalogue/pipeline change 60: pkg:outcome/daily-sales-report@1.1, lifecycle
  Rebuilt: nothing.
```

Two teams' copies aren't used by anything that still runs. Each team is asked whether its own can go:

```bash
./demo approve retire-staging-cleaning
```

```text
Approving retire-staging-cleaning

2026-12-22 18:38:36 cleaning: approval retire-staging-cleaning. Approved as cleaning, the owner of
staging-cleaning.
  Evidence: no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now,
staging nothing.

2026-12-22 18:38:36 governor: retire staging-cleaning. Nothing still running writes or reads the staging
copies cleaning made, so the location is retired.
  Evidence: no recipe still running (1.2) stages there: what cleaning did there runs inside a pass now,
staging nothing.
  Changed: pkg:catalogue/pipeline change 61: pkg:location/staging-cleaning, lifecycle
  Rebuilt: nothing.
```

```bash
./demo approve retire-staging-enrichment
```

Intake's copy stays, because the new pipeline reads from it. The teams still own their work. It is done inside the
bundle now, and must still keep to their contracts.

## 8. A change that is meant to differ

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

Every check passes, because a refund looks like any other order. Then Reporting finds that a refund is being counted as
a sale, so every region's sales are too high. Its fix is meant to change the report, so "is it the same?" is the wrong
question. Instead, the fix says what will differ, and why:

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

Two nights differ `as declared`, which means only where the fix said they would. The third is held. On 2027-01-12 one
shop's old till wrote `yes` for a refund, where the others write `true`. (This was planted too.) The fix takes the
refund off, as it should, but the rule `refund = true` doesn't cover it, so a person has to look:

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

The rule explains 1433.92 of the difference in Scotland, and leaves 312.60. That is twice what the old till wrote as
`yes`: once because it should never have been added, and once because it should be taken off. So the figure is right.
Reporting owns the report, so Reporting says so, which is called signing it off:

```bash
./demo approve sign-off-1.3-2027-01-12
```

```text
Approving sign-off-1.3-2027-01-12

2026-12-22 18:38:39 reporting: approval sign-off-1.3-2027-01-12. Approved as reporting, the owner of
2027-01-12's rows.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.

2026-12-22 18:38:39 governor: sign-off daily-sales-report@1.3. Rows 1.3 says may differ, where its rule
doesn't account for the difference. The location's owner checks the figures; signed off, the rows are kept
with the version, which is then validated by hand, and they join the regression cases.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.
  Changed: pkg:catalogue/pipeline-workshop change 5: pkg:outcome/daily-sales-report@1.3, differs
  Rebuilt: nothing.
```

Now the fix can take over, and every team is asked, as before. Approve it, and run the night after:

```bash
./demo approve publish-1.3
```

```bash
./demo night 2027-01-14
```

```text
Night 2027-01-14: live 2027-01-14.1 by daily-sales-report@1.2, shadow 2027-01-14.2 by daily-sales-report@1.3;
  the report differs as declared: 5 rows expected (refund = true accounts for them).
  2026-12-22 18:38:39 governor: publish daily-sales-report@1.3. Approved by all four owners, and 2027-01-14's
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

The first week of January went to the board with refunds counted as sales. Make those nights' reports again with the
fix. They go to shadow, and each is compared with the one the board was given:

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

Every night from the 4th to the 13th now has a report made with the fix, which differs from the board's only where the
fix said it would. The governor proposes correcting the past by pointing each night's `live` name to that report.
Approve it, as Reporting:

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

Every row that changed on those nights is now kept as a test, called a regression case. Any later version must get the
same figures from the same nights' orders:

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

The fixed pipeline makes the board's report, and the one before it is now the fallback, kept until each kind of night
has gone well without it. `live` still shows the newest night: correcting an earlier night changes that night's report,
and not the one the board sees today.

## Every decision, on record

```bash
./demo decisions --short
```

```text
Decisions
  2026-12-22 18:38  intake  approval publish-1.2, on 2026-12-12
  2026-12-22 18:38  cleaning  approval publish-1.2, on 2026-12-12
  2026-12-22 18:38  enrichment  approval publish-1.2, on 2026-12-12
  2026-12-22 18:38  reporting  approval publish-1.2, on 2026-12-12
  2026-12-22 18:38  governor  wait-stopped publish-1.2, on 2026-12-13
  2026-12-22 18:38  intake  approval publish-1.2, on 2026-12-13
  2026-12-22 18:38  cleaning  approval publish-1.2, on 2026-12-13
  2026-12-22 18:38  enrichment  approval publish-1.2, on 2026-12-13
  2026-12-22 18:38  reporting  approval publish-1.2, on 2026-12-13
  2026-12-22 18:38  governor  publish daily-sales-report@1.2, on 2026-12-14: catalogue 58, 59; names moved, nothing rebuilt
  2026-12-22 18:38  intake  approval retire-1.1, on 2026-12-31
  2026-12-22 18:38  cleaning  approval retire-1.1, on 2026-12-31
  2026-12-22 18:38  enrichment  approval retire-1.1, on 2026-12-31
  2026-12-22 18:38  reporting  approval retire-1.1, on 2026-12-31
  2026-12-22 18:38  governor  retire daily-sales-report@1.1, on 2026-12-31: catalogue 60
  2026-12-22 18:38  cleaning  approval retire-staging-cleaning, on 2026-12-31
  2026-12-22 18:38  governor  retire staging-cleaning, on 2026-12-31: catalogue 61
  2026-12-22 18:38  enrichment  approval retire-staging-enrichment, on 2026-12-31
  2026-12-22 18:38  governor  retire staging-enrichment, on 2026-12-31: catalogue 62
  2026-12-22 18:38  reporting  approval sign-off-1.3-2027-01-12, on 2027-01-13
  2026-12-22 18:38  governor  sign-off daily-sales-report@1.3, on 2027-01-13: catalogue 5
  2026-12-22 18:38  intake  approval publish-1.3, on 2027-01-13
  2026-12-22 18:38  cleaning  approval publish-1.3, on 2027-01-13
  2026-12-22 18:38  enrichment  approval publish-1.3, on 2027-01-13
  2026-12-22 18:38  reporting  approval publish-1.3, on 2027-01-13
  2026-12-22 18:38  governor  publish daily-sales-report@1.3, on 2027-01-14: catalogue 64, 65; names moved, nothing rebuilt
  2026-12-22 18:38  reporting  approval correct-2027-01-04-to-2027-01-13, on 2027-01-14
  2026-12-22 18:38  governor  correct daily-sales-report@1.3, on 2027-01-14; names moved, nothing rebuilt
```

`./demo decisions` shows each one in full, with the evidence it rested on and what it changed.

## Things to try

- `./demo fallback "why"` goes back to the fallback at once, with no proposal to approve. The recipe that was making
  the board's report goes back on trial.
- `./demo withdraw-approval publish-1.2 --as cleaning "why"` lets one team change its mind, while everybody is waiting
  for the one more night. Nothing is published until it approves again.
- `./demo night <night> --fault-in-pass` makes the bundle lose its last order. The checks notice, and the governor
  proposes ending the trial.
- `./demo run-plan 2026-12-10` runs the planner's pipeline on its own, and `./demo evidence` compares what runs
  really cost with what the catalogue says.

## When you're done

```bash
./demo down
```

```text
Stopped, and the run's records removed.
```

## Where next

- **The same shops, later on:** [Work you don't run](partners-guide.md) and [One late file](network-guide.md).
- **Why it works this way:** [the article](articles/reshaping-the-pipeline.md), and how it was built, in
  [the plan](history/data-pipeline-demo-plan.md).
