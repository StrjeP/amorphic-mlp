# Making room

**Being built.** The plan is [docs/capacity-demo-plan.md](../docs/capacity-demo-plan.md).

Every night the shops' orders arrive, and a sales report is made by morning. The disk is slowly filling. So far the
demo shows the problem, and the governor seeing it three weeks before it hurts anyone. Making room is next.

It needs Java 21, curl and jq. There is no Docker and no cloud account.

## See it coming

From the top of the repository, run the nights up to 3 December:

```bash
./capacity-demo until 2026-12-03
```

The report arrives every morning, so nothing looks wrong. Then see where the disk is heading:

```bash
./capacity-demo forecast
```

```
The disk, week by week: # measured, - forecast

  Wed 07 Oct 2026  7.7 MB   |#######
  Wed 14 Oct 2026  10.6 MB  |##########
  Wed 21 Oct 2026  13.5 MB  |#############
  Wed 28 Oct 2026  16.5 MB  |################
  Wed 04 Nov 2026  19.4 MB  |###################
  Wed 11 Nov 2026  22.2 MB  |######################
  Wed 18 Nov 2026  25.1 MB  |#########################
  Wed 25 Nov 2026  28.0 MB  |############################
  Wed 02 Dec 2026  31.0 MB  |##############################
  Thu 03 Dec 2026  31.4 MB  |###############################
  Thu 10 Dec 2026  34.3 MB  |----------------------------------
  Thu 17 Dec 2026  37.3 MB  |-------------------------------------
  Thu 24 Dec 2026  40.2 MB  |----------------------------------------  full

The disk holds 40.0 MB, the full width.

The governor
The disk will be full on the night of Thu 24 Dec 2026, 21 nights away.
What that stops: the daily sales report, due by 07:00 on Fri 25 Dec 2026.
What this rests on: the last 14 nights, which took 420 KB each.
```

The forecast is a straight line through the last 14 nights, which you can check with a ruler. The governor speaks up
when the disk would be full within 21 nights. Both numbers are in [governor-rules.yaml](governor-rules.yaml).

## What could be done about it

Each kind of data says what it needs in the [catalogue](catalogue.yaml): how long it is kept, how long it must be quick
to read, and whether it can be made again. What may be done with it follows from that:

```bash
./capacity-demo data
```

```
What is on the disk after the night of Thu 03 Dec 2026, and what its specification says

  data                size     what it needs                                       owner
  working-copies      20.1 MB  keep for 7 days; can be made again from the orders  reporting
  orders              6.5 MB   keep for 7 years, quick to read for 90 days         intake
  exports-old         4.8 MB   nobody has said                                     nobody
  daily-sales-report  0.0 MB   keep always                                         reporting

So, if room is needed

  working-copies      17.8 MB  may be deleted: 57 nights older than it needs to be kept
  working-copies      2.2 MB   stays: 7 nights
  orders              6.5 MB   stays: 64 nights
  exports-old         4.8 MB   ask: nobody has said how long to keep it
  daily-sales-report  0.0 MB   stays: 64 nights

Nothing has been changed. This is only what the specifications allow.
```

## Do nothing, and see if it was right

```bash
./capacity-demo until 2026-12-23
```

```bash
./capacity-demo run
```

```
The night of Thu 24 Dec 2026
No report in the morning.
Why: step 'remove-duplicates': the disk is full: working-copies/2026-12-24/without-duplicates.csv needs 99 KB and 67 KB is free

The governor
The disk is full. The first warning came after the night of Thu 03 Dec 2026, and named Thu 24 Dec 2026.
What that stops: the daily sales report, due by 07:00 each morning.
```

From the next night there isn't room even to keep the shops' orders.

To stop it, and start again from the first night next time:

```bash
./capacity-demo down
```

## What is real

| Real | Made up |
|---|---|
| The files, and every read and write | The shops, their customers and their orders |
| The limit: a write that doesn't fit fails | The size of the disk, 40 MB, small on purpose |
| The measurements, the forecast, and whether the report arrived | The dates: months of nights run in seconds |
