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

The commands print more than the tour does, and a few words come up again and again. You don't need to learn these now: come
back when you meet one.

| Word | What it means here |
|---|---|
| **pass** | One reading of the whole night's orders |
| **staging** | The place where a team keeps its copies of a night's orders |
| **dedupe**, **deduplicated** | Taking out orders that were sent twice; having none left |
| **join** | Adding each customer's region to their orders |
| **contract** | What a step says it needs and what it guarantees |
| **catalogue** | The list of every step and version there is, with their contracts |
| **recipe** | The list of steps that makes the report. `daily-sales-report 1.1` is the teams' recipe, and `1.2` is the shorter one |
| **joined** | Several steps done together, in one pass |
| **workshop** | Where a new version is kept until it has earned its place in the catalogue |
| **live**, **shadow** | The report the board reads; the one that is only compared |
| **expectation** | What a report must be, and by when. It is **met** or **not met** |
| **hash** | A short fingerprint of a file. Two files with the same hash are the same |
| **fallback** | The old recipe, kept ready in case it is needed |
| **governor** | The part of the system that reads the evidence and proposes each change. A person approves it |
| `2026-12-04.1` | One report: the first one made for that night |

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
Its recipe, daily-sales-report 1.1, was written by hand, from each team's own steps.

  team        step                        passes  copies  rows read  copy kept in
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

What was checked on the way, and what each check found. These results are kept with the report.

  step                        the orders are  passed  found                                     in
  intake                      complete        yes     rows checked 2125, rows rejected 0        staging/intake/2026-12-04/orders.csv
  cleaning-check              complete        yes     rows checked 2125, rows rejected 0        staging/intake/2026-12-04/orders.csv
  cleaning-dedupe             deduplicated    yes     duplicates removed 60, rows checked 2125  staging/cleaning/2026-12-04/orders.csv
  enrichment-check            deduplicated    yes     rows checked 2065, rows rejected 0        staging/cleaning/2026-12-04/orders.csv
  reporting-check-fields      complete        yes     rows checked 2065, rows rejected 0        staging/enrichment/2026-12-04/orders.csv
  reporting-check-duplicates  deduplicated    yes     rows checked 2065, rows rejected 0        staging/enrichment/2026-12-04/orders.csv
  reporting-sum               complete        yes     orders counted 2065, rows checked 2065    reports/daily-sales/2026-12-04/d541533ec4f7.csv

Side by side: intake and enrichment-customers, since neither needs the other.
8 passes, 3 copies.

This is the live report for the night, 2026-12-04.1.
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

Two passes and one copy, instead of eight and three. The plan leaves out the checks that add nothing. It also joins
three steps into one: taking out repeats, adding regions and adding up each deal with one order at a time,
so each order can be read once and go straight through all three. The joined step crosses the lines between three teams, so
no team could have drawn it alone.

## 4. Side by side

A plan is only a plan until it has run. Put it on trial, where it runs every night but is only compared:

```bash
./demo shadow
```

```text
On trial: daily-sales-report 1.2, the planner's recipe
The planner has put it in the workshop, where new recipes are kept until they earn their place.
It now runs in shadow: every night, beside the recipe in use and on the same orders. Its report is kept and
compared. The board still gets the usual one.

What is expected of it, every night: a report that is complete, with nothing counted twice, by 07:00 (its
owners are told at 06:00 if it isn't there), and exactly the same as the live one. After 7 nights in a row
like that, it can be proposed for use. A night that misses is reported to its owners, and doesn't count.
```

Now run the nights up to 2026-12-12. Each night both pipelines run on the same orders. The board gets the report from
the teams' pipeline, `live`. The planner's report is kept in `shadow`, and nobody relies on it:

```bash
./demo nights 2026-12-05 2026-12-12
```

```text
Night 2026-12-05: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-06: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-07: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-08: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-09: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-10: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
Night 2026-12-11: stopped, and no report was made. step 'intake': 3 row(s) of norwich.csv fail the field
  check; the first, row 82: a field is missing
Night 2026-12-12: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
```

On 2026-12-11 a till left the amount off a few orders. (This was planted.) Intake's check stopped both pipelines, so
there was no report that night, which is better than a wrong one. Every other night the two reports were the same. Now
see whether each report met its expectation:

```bash
./demo deliveries
```

```text
Each night's report, as things stood at 2026-12-22 20:56

  night       live          came   expected  shadow        came   expected  compared  same checks
  2026-12-04  2026-12-04.1  02:00  met       -             -      -         -         -
  2026-12-05  2026-12-05.1  02:00  met       2026-12-05.2  02:00  met       the same  yes
  2026-12-06  2026-12-06.1  02:00  met       2026-12-06.2  02:00  met       the same  yes
  2026-12-07  2026-12-07.1  02:00  met       2026-12-07.2  02:00  met       the same  yes
  2026-12-08  2026-12-08.1  02:00  met       2026-12-08.2  02:00  met       the same  yes
  2026-12-09  2026-12-09.1  02:00  met       2026-12-09.2  02:00  met       the same  yes
  2026-12-10  2026-12-10.1  02:00  met       2026-12-10.2  02:00  met       the same  yes
  2026-12-12  2026-12-12.1  02:00  met       2026-12-12.2  02:00  met       the same  yes

The recipe on trial, daily-sales-report 1.2, has met its expectation 7 nights in a row, of 7 needed, so it is
proposed for use: see ./demo propose.
The latest live report is 2026-12-12.1, for the night of 2026-12-12.
The latest shadow report is 2026-12-12.2, for the night of 2026-12-12.
```

The two columns to look at are `expected`, which says whether a report was right and on time, and `compared`, which says
whether the two were the same. Seven nights in a row, they were.

## 5. Every team agrees

That is enough for the governor to propose that the new pipeline takes over, which the demo calls publishing it:

```bash
./demo propose
```

```text
Proposal publish-1.2: put daily-sales-report 1.2 into use
It has met its expectation, so it can take over. It replaces the steps of every team below, so each of them
approves. Then it waits for one more night that meets its expectation. The report it made that night becomes
the live one: nothing is made again.

Evidence:
  - met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed
  - each night it made exactly the same report as the live one, and passed the same checks
  - its latest report is 2026-12-12.2 (hash 6a5e3a726963): complete (2 checks passed), deduplicated (1 check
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
  - the live report becomes 2026-12-12.2 (it was 2026-12-12.1)
  - the shadow report becomes 2026-12-12.1 (it was 2026-12-12.2)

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

2026-12-22 20:56:27 intake approved publish-1.2. It owns intake. Still to approve: cleaning, enrichment and
reporting.
  Evidence: met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-12.2 (hash
6a5e3a726963): complete (2 checks passed), deduplicated (1 check passed).

...

2026-12-22 20:56:27 reporting approved publish-1.2. It owns reporting-check-fields,
reporting-check-duplicates and reporting-sum. Every owner has approved, so it takes over after the next
night's run, if that run meets its expectation.
  Evidence: met its expectation 7 nights in a row, 2026-12-05 to 2026-12-12, of 7 needed; each night it made
exactly the same report as the live one, and passed the same checks; its latest report is 2026-12-12.2 (hash
6a5e3a726963): complete (2 checks passed), deduplicated (1 check passed).
```

Each approval is recorded with the evidence that team was shown. All four have approved, but one more night still has
to go well. Make that night go wrong. The new pipeline starts at 07:15, and its report is given up on at 07:00:

```bash
./demo night 2026-12-13 --shadow-late
```

```text
Night 2026-12-13: version 1.1 made the live report, and 1.2 made one in shadow, starting late, at 07:15:
  exactly the same.
  2026-12-22 20:56:28 the governor didn't go ahead with publish-1.2. 2026-12-13's run didn't meet its
  expectation. The approvals were given before that, so each owner is asked again.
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
Night 2026-12-14: version 1.1 made the live report, and 1.2 made one in shadow: exactly the same.
  2026-12-22 20:56:29 the governor put daily-sales-report 1.2 into use. Approved by all four owners, and
  2026-12-14's run met its expectation.
    Evidence: approved by intake, cleaning, enrichment and reporting on the evidence up to 2026-12-13; on
  2026-12-14, the night after the last approval, it made 2026-12-14.2: exactly the same report as the live one;
  it passed the same checks.
    Changed: daily-sales-report 1.2: its description, its recipe, its plan, who may see it and what is expected
  of it (change 58 in the catalogue)
    Changed: daily-sales-report 1.1: who may see it (change 59 in the catalogue)
    The live report is now 2026-12-14.2 (it was 2026-12-14.1)
    The shadow report is now 2026-12-14.1 (it was 2026-12-14.2)
    Nothing was made again: these reports already existed.
```

The new pipeline now makes the board's report. Look at the last three lines. The live report for that
night is now the one the new pipeline had already made and the governor had already compared. Nothing was made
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
Night 2026-12-15: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-16: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
Night 2026-12-17: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
...
Night 2026-12-25: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-26: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-27: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
```

On a night when the fallback isn't needed, it doesn't run at all. See where things stand:

```bash
./demo inventory
```

```text
The sales report: what the board sees, and what is kept beside it

  which   report        hash          made by                 came   expected  checks
  live    2026-12-27.1  cf2c69c86d5c  daily-sales-report 1.2  02:00  met       complete (2 checks passed), deduplicated (1 check passed)
  shadow  2026-12-27.2  cf2c69c86d5c  daily-sales-report 1.1  02:00  met       complete (4 checks passed), deduplicated (3 checks passed)

The recipes for the report:

  daily-sales-report 1.0  in the catalogue  an older version, not run
  daily-sales-report 1.1  in the catalogue  the fallback: its report goes to shadow
  daily-sales-report 1.2  in the catalogue  in use: makes the live report

The fallback, daily-sales-report 1.1, is kept until each kind of night has gone well without it.
Counted since 2026-12-14:

  kind of night  so far  good in a row  needed  at most  still kept for
  any night      13      13             7       30       no, since 2026-12-21
  Sunday         2       2              2       8        no, since 2026-12-27
  month end      0       0              1       4        yes
  quarter end    0       0              1       2        yes

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.1's intake, 1.2's intake-land-orders
  staging-cleaning    cleaning    written by 1.1's cleaning-dedupe
  staging-enrichment  enrichment  written by 1.1's enrichment-join
```

The table by kind of night is the one to read. Ordinary nights and Sundays have gone well often enough, so the fallback
is no longer kept for those. A month end and a quarter end haven't come yet, so it is still kept for them.

## 7. Switched off

Run to the end of the month, which is also the end of the quarter, and see what the governor proposes:

```bash
./demo nights 2026-12-28 2026-12-31
```

```text
Night 2026-12-28: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-29: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-30: version 1.2 made the live report. The fallback, 1.1, wasn't needed.
Night 2026-12-31: version 1.2 made the live report, and 1.1 made one in shadow: exactly the same.
```

```bash
./demo propose
```

```text
Proposal retire-1.1: retire daily-sales-report 1.1
It was kept to fall back to. Every kind of night has now gone well without it, so it can stop running beside
1.2. The reports it made are kept.

Evidence:
  - 1.2 has made the live report since 2026-12-14
  - any night: not needed since 2026-12-21, after 7 good nights in a row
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
```

Every kind of night has now gone well without the old pipeline, so it can be switched off, which is called retiring it.
The four teams own it, so they decide:

```bash
./demo approve retire-1.1
```

```text
Approving retire-1.1

...

2026-12-22 20:56:35 the governor retired daily-sales-report 1.1. It was kept to fall back to. Every kind of
night has now gone well without it, so it can stop running beside 1.2. The reports it made are kept.
  Evidence: 1.2 has made the live report since 2026-12-14; any night: not needed since 2026-12-21, after 7
good nights in a row; Sunday: not needed since 2026-12-27, after 2 good Sundays in a row; month end: not
needed since 2026-12-31, after a good month end; quarter end: not needed since 2026-12-31, after a good
quarter end.
  Changed: daily-sales-report 1.1: whether it may be used (change 60 in the catalogue)
```

Two teams' copies aren't used by anything that still runs. Each team is asked whether its own can go:

```bash
./demo approve retire-staging-cleaning
```

```text
Approving retire-staging-cleaning

2026-12-22 20:56:35 cleaning approved retire-staging-cleaning. It owns staging-cleaning.
  Evidence: no recipe still running (1.2) keeps a copy there: what cleaning did is now part of a joined step,
which keeps none.

2026-12-22 20:56:35 the governor retired staging-cleaning. Nothing still running writes or reads the copies
cleaning kept there, so it can be retired.
  Evidence: no recipe still running (1.2) keeps a copy there: what cleaning did is now part of a joined step,
which keeps none.
  Changed: staging-cleaning: whether it may be used (change 61 in the catalogue)
```

```bash
./demo approve retire-staging-enrichment
```

Intake's copy stays, because the new pipeline reads from it. The teams still own their work. It is done inside the
joined step now, and must still keep to their contracts.

## 8. A change that is meant to differ

In January the tills start sending refunds in the same files as sales. Run a week:

```bash
./demo nights 2027-01-04 2027-01-10
```

```text
Night 2027-01-04: version 1.2 made the live report.
Night 2027-01-05: version 1.2 made the live report.
...
Night 2027-01-10: version 1.2 made the live report.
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
```

Run three nights with the fix on trial:

```bash
./demo nights 2027-01-11 2027-01-13
```

```text
Night 2027-01-11: version 1.2 made the live report, and 1.3 made one in shadow. It differs only where it
  should: 5 rows explained by refund = true.
Night 2027-01-12: version 1.2 made the live report, and 1.3 made one in shadow. It differs: 4 rows explained
  by refund = true, 1 row the rule doesn't explain, for a person to sign off.
Night 2027-01-13: version 1.2 made the live report, and 1.3 made one in shadow. It differs only where it
  should: 5 rows explained by refund = true.
```

```bash
./demo deliveries
```

```text
  night       live          came   expected  shadow        came   expected      compared     same checks
  ...
  2027-01-11  2027-01-11.1  02:00  met       2027-01-11.2  02:00  met           as intended  yes
  2027-01-12  2027-01-12.1  02:00  met       2027-01-12.2  02:00  for a person  to sign off  yes
  2027-01-13  2027-01-13.1  02:00  met       2027-01-13.2  02:00  met           as intended  yes

2026-12-13, shadow: didn't meet its expectation: arrived at 07:15, after 07:00. So its owners are told and
the night doesn't count.

2027-01-12, shadow: held for a person. It differs: 4 rows explained by refund = true, 1 row the rule doesn't
explain, for a person to sign off.

The recipe on trial, daily-sales-report 1.3, has met its expectation 1 night in a row, of 3 needed.
The latest live report is 2027-01-13.1, for the night of 2027-01-13.
The latest shadow report is 2027-01-13.2, for the night of 2027-01-13.
```

Two nights differ `as intended`, which means only where the fix said they would. The third is held for a person. On 2027-01-12 one
shop's old till wrote `yes` for a refund, where the others write `true`. (This was planted too.) The fix takes the
refund off, as it should, but the rule `refund = true` doesn't cover it, so a person has to look:

```bash
./demo propose
```

```text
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

The rule explains 1433.92 of the difference in Scotland, and leaves 312.60. That is twice what the old till wrote as
`yes`: once because it should never have been added, and once because it should be taken off. So the figure is right.
Reporting owns the report, so Reporting says so, which is called signing it off:

```bash
./demo approve sign-off-1.3-2027-01-12
```

```text
Approving sign-off-1.3-2027-01-12

2026-12-22 20:56:37 reporting approved sign-off-1.3-2027-01-12. It owns 2027-01-12's rows.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.

2026-12-22 20:56:37 the governor recorded the figures signed off for daily-sales-report 1.3. Version 1.3 was
meant to change these figures, but its rule doesn't explain all of the change. The team that owns the report
checks them by hand. Once signed off, they are kept as test cases: a later version must give the same figures.
  Evidence: 2027-01-12, Scotland: sales was 24951.82, 1.3 makes it 23205.30; refund = true accounts for
-1433.92, leaving -312.60.
  Changed: daily-sales-report 1.3: where it may differ (change 5 in the workshop)
```

Now the fix can take over, and every team is asked, as before. Approve it, and run the night after:

```bash
./demo approve publish-1.3
```

```bash
./demo night 2027-01-14
```

```text
Night 2027-01-14: version 1.2 made the live report, and 1.3 made one in shadow. It differs only where it
  should: 5 rows explained by refund = true.
  2026-12-22 20:56:38 the governor put daily-sales-report 1.3 into use. Approved by all four owners, and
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
```

The first week of January went to the board with refunds counted as sales. Make those nights' reports again with the
fix. They go to shadow, and each is compared with the one the board was given:

```bash
./demo replay 2027-01-04 2027-01-10
```

```text
Making the reports for 2027-01-04 to 2027-01-10 again in shadow, with the recipe now in use
  2027-01-04: 1.3 made 2027-01-04.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-05: 1.3 made 2027-01-05.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-06: 1.3 made 2027-01-06.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-07: 1.3 made 2027-01-07.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-08: 1.3 made 2027-01-08.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-09: 1.3 made 2027-01-09.2. It differs only where it should: 5 rows explained by refund = true.
  2027-01-10: 1.3 made 2027-01-10.2. It differs only where it should: 5 rows explained by refund = true.
```

Every night from the 4th to the 13th now has a report made with the fix, which differs from the board's only where the
fix said it would. The governor proposes correcting the past, by making that the live report for each night.
Approve it, as Reporting:

```bash
./demo approve correct-2027-01-04-to-2027-01-13
```

```text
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

Every row that changed on those nights is now kept as a test. Any later version must get the
same figures from the same nights' orders:

```bash
./demo regressions
```

```text
Figures that changed on purpose, kept as test cases: a later version must give the same ones

  night       region      sales were  now       why it is right         accepted in
  2027-01-12  East        25436.84    24368.26  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-12  North       23356.84    22859.58  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-12  Scotland    24951.82    23205.30  a person signed it off  sign-off-1.3-2027-01-12
  2027-01-12  South West  25838.96    25108.32  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-12  Wales       20944.13    20434.47  the rule explains it    sign-off-1.3-2027-01-12
  2027-01-04  East        26022.14    25091.56  the rule explains it    correct-2027-01-04-to-2027-01-13
  2027-01-04  North       23208.81    21137.55  the rule explains it    correct-2027-01-04-to-2027-01-13
  ...
```

```bash
./demo inventory
```

```text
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

The fallback, daily-sales-report 1.2, is kept until each kind of night has gone well without it.
Counted since 2027-01-14:

  kind of night  so far  good in a row  needed  at most  still kept for
  any night      0       0              7       30       yes
  Sunday         0       0              2       8        yes
  month end      0       0              1       4        yes
  quarter end    0       0              1       2        yes

The copies the teams keep of a night's orders (staging):

  staging-intake      intake      written by 1.2's intake-land-orders, 1.3's intake-land-orders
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
  2026-12-22 20:56  intake approved publish-1.2, after the night of 2026-12-12
  2026-12-22 20:56  cleaning approved publish-1.2, after the night of 2026-12-12
  2026-12-22 20:56  enrichment approved publish-1.2, after the night of 2026-12-12
  2026-12-22 20:56  reporting approved publish-1.2, after the night of 2026-12-12
  2026-12-22 20:56  the governor didn't go ahead with publish-1.2, after the night of 2026-12-13
  2026-12-22 20:56  intake approved publish-1.2, after the night of 2026-12-13
  2026-12-22 20:56  cleaning approved publish-1.2, after the night of 2026-12-13
  2026-12-22 20:56  enrichment approved publish-1.2, after the night of 2026-12-13
  2026-12-22 20:56  reporting approved publish-1.2, after the night of 2026-12-13
  2026-12-22 20:56  the governor put daily-sales-report 1.2 into use, after the night of 2026-12-14 (changes 58 and 59 in the catalogue)
  2026-12-22 20:56  intake approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  cleaning approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  enrichment approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  reporting approved retire-1.1, after the night of 2026-12-31
  2026-12-22 20:56  the governor retired daily-sales-report 1.1, after the night of 2026-12-31 (change 60 in the catalogue)
  2026-12-22 20:56  cleaning approved retire-staging-cleaning, after the night of 2026-12-31
  2026-12-22 20:56  the governor retired staging-cleaning, after the night of 2026-12-31 (change 61 in the catalogue)
  2026-12-22 20:56  enrichment approved retire-staging-enrichment, after the night of 2026-12-31
  2026-12-22 20:56  the governor retired staging-enrichment, after the night of 2026-12-31 (change 62 in the catalogue)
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

`./demo decisions` shows each one in full, with the evidence it rested on and what it changed.

## Things to try

- `./demo fallback "why"` goes back to the fallback at once, with no proposal to approve. The recipe that was making
  the board's report goes back on trial.
- `./demo withdraw-approval publish-1.2 --as cleaning "why"` lets one team change its mind, while everybody is waiting
  for the one more night. Nothing is published until it approves again.
- `./demo night <night> --fault-in-pass` makes the new pipeline lose its last order. The checks notice, and the governor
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
