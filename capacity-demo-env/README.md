# Making room

**Being built.** The plan is [docs/capacity-demo-plan.md](../docs/capacity-demo-plan.md).

Every night the shops' orders arrive, and a sales report is made by morning. The disk is slowly filling. The
governor sees it three weeks before it hurts anyone, and makes room by deleting what needn't be kept, then by
moving what needn't be quick to read, then asking about what nobody has described. It buys more storage last.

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

## Make room

The governor doesn't only warn. `./capacity-demo disk` ends with what it proposes:

```
The governor
The disk will be full on the night of Thu 24 Dec 2026, 21 nights away.
What that stops: the daily sales report, due by 07:00 on Fri 25 Dec 2026.
What this rests on: the last 14 nights, which took 420 KB each.

It proposes: delete the working copies for 57 nights, Thu 01 Oct 2026 to Thu 26 Nov 2026.
  Room it makes:     17.8 MB
  The disk would be: full on the night of Fri 05 Feb 2027 instead
  In use:            none of them, as far as anyone has said
  Can it be undone:  no, but they can be made again from the orders
  Who must agree:    reporting, who owns the data
To approve it: ./capacity-demo approve delete-working-copies-to-2026-11-26
To approve this kind of change from now on: add --always
```

You are the data's owner here, so say yes:

```bash
./capacity-demo approve delete-working-copies-to-2026-11-26
```

```
Deleted: the working copies for 57 nights
Approved by you, as reporting, who owns the data.
Room promised: 17.8 MB. Room made: 17.8 MB, as it promised.

The disk: 13.5 MB of 40.0 MB used, 26.5 MB free
  [################..................................]

  orders              6.5 MB  448 files
  exports-old         4.8 MB  8 files
  working-copies      2.2 MB  21 files
  daily-sales-report  0.0 MB  64 files

The governor
Nothing to do yet. At this rate the disk is full on the night of Fri 05 Feb 2027, 64 nights away.
```

Then let Christmas come:

```bash
./capacity-demo until 2026-12-24
```

The report arrives every morning. A night that was deleted still says what became of it:

```bash
./capacity-demo read working-copies 2026-10-01
```

```
pkg:dataset/working-copies?id=2026-10-01
It isn't here any more.
Deleted after the night of Thu 03 Dec 2026, approved by you as reporting.
It was 3 files, 313 KB.
It can be made again from the orders of the same night, which are still here.
```

Nothing is deleted while anything uses it. To keep a night you are still looking at, reserve it before you approve, and
release it when you have finished:

```bash
./capacity-demo reserve working-copies 2026-11-10 "still checking it"
```

```bash
./capacity-demo release working-copies 2026-11-10
```

## When deleting isn't enough

On 25 January twelve more shops open, and three times as many orders arrive each night. Carry on from Christmas, and
approve what the governor proposes:

```bash
./capacity-demo until 2027-01-16
```

```bash
./capacity-demo approve delete-working-copies-to-2027-01-09
```

```bash
./capacity-demo until 2027-01-30
```

```bash
./capacity-demo approve delete-working-copies-to-2027-01-23
```

This time there is too little left to delete. Orders must be kept for seven years, so they can't go, but after 90 days
they needn't be quick to read. So the governor proposes something else:

```
It proposes: move the orders for 32 nights, Thu 01 Oct 2026 to Sun 01 Nov 2026, to slower storage.
  Room it makes:     3.3 MB
  The disk would be: full on the night of Wed 24 Feb 2027 instead
  Where they go:     still found by the same name; each file takes 0.2 seconds longer to come
  What it costs:     3 pence more a month; the disk costs the same however full it is
  Can it be undone:  yes, while the disk has room for them
  Who must agree:    you, in charge of the system
To approve it: ./capacity-demo approve move-orders-to-2026-11-01
To approve this kind of change from now on: add --always
```

```bash
./capacity-demo approve move-orders-to-2026-11-01
```

```
Moved to slower storage: the orders for 32 nights
Approved by you, in charge of the system.
Room promised: 3.3 MB. Room made: 3.3 MB, as it promised.
Every copy was checked against its original before the original was removed.
To bring them back: ./capacity-demo undo move-orders-to-2026-11-01

The disk: 21.1 MB of 40.0 MB used, 18.9 MB free
  [##########################........................]

  orders              10.3 MB  702 files
  working-copies      6.0 MB   21 files
  exports-old         4.8 MB   8 files
  daily-sales-report  0.0 MB   122 files

On slower storage, off the disk: 3.3 MB (orders)

The governor
Nothing to do yet. At this rate the disk is full on the night of Wed 24 Feb 2027, 25 nights away.
```

Anyone who asks for an old night still gets it by the same name, only more slowly:

```bash
./capacity-demo read orders 2026-10-01
```

```
pkg:dataset/orders?id=2026-10-01
It has moved to slower storage, so its 7 files took 1.4 seconds to come.
It is the same as the day it moved: its hash matches.
orders/2026-10-01/bristol.csv, 301 lines:
  order_id,shop,customer_id,ordered_on,amount
  BRI-20261001-0001,bristol,C0051,2026-10-01,114.06
  BRI-20261001-0002,bristol,C0331,2026-10-01,9.38
...
```

Each night is copied, its copy is checked, its name is pointed at the copy, and only then does the original go. That
order isn't written down anywhere: each step says in the catalogue what must be true before it runs, and the planner
works it out. A move can be undone, while the disk has room:

```bash
./capacity-demo undo move-orders-to-2026-11-01
```

## Say yes once

With three times the orders, there is something to approve nearly every night. So you can approve a kind of change from
then on, while approving one of them. Start again with `./capacity-demo down`, and add `--always`:

```bash
./capacity-demo until 2026-12-03
```

```bash
./capacity-demo approve delete-working-copies-to-2026-11-26 --always
```

```bash
./capacity-demo until 2027-02-13
```

```
72 nights run: Fri 04 Dec 2026 to Sat 13 Feb 2027
The report arrived every morning.

Done without asking, as approved in advance:
  deleted the working copies for 72 nights, 30.7 MB, in 17 goes
```

The old copies went as they came of age, and nobody was asked. The same things are checked each time, so whatever is in
use or reserved is left alone. The governor counts all this in when it looks ahead, and speaks up when that won't keep a
tenth of the disk free:

```
The governor
Even with what you have approved in advance, less than a tenth of the disk will be free on the night of Sat 06 Mar 2027, 21 nights away.
It will be full on the night of Fri 19 Mar 2027.
What that stops: the daily sales report, due by 07:00 on Sat 20 Mar 2027.
What this rests on: the last 14 nights, which took 1229 KB each.

Approved in advance:
  delete the working copies once they needn't be kept (you, since Thu 03 Dec 2026)

It proposes: move the orders for 46 nights, Thu 01 Oct 2026 to Sun 15 Nov 2026, to slower storage.
  Room it makes:     4.7 MB
  The disk would be: full on the night of Sun 04 Apr 2027 instead
  Where they go:     still found by the same name; each file takes 0.2 seconds longer to come
  What it costs:     5 pence more a month; the disk costs the same however full it is
  Can it be undone:  yes, while the disk has room for them
  Who must agree:    you, in charge of the system
To approve it: ./capacity-demo approve move-orders-to-2026-11-15
To approve this kind of change from now on: add --always
```

```bash
./capacity-demo approve move-orders-to-2026-11-15 --always
```

To be asked again, take one back. It also stops by itself if the data's specification or its owner changes, since that
isn't what you said yes to, and if you undo such a move. This takes one back, so leave it for now if you are following
the story:

```bash
./capacity-demo ask-again delete-working-copies
```

## Ask, then buy

Nobody has ever said what is in `exports-old`, so it has been left alone. By the middle of March, deleting and moving
aren't enough to keep a tenth of the disk free, and the governor asks:

```bash
./capacity-demo until 2027-03-18
```

```
It asks: what is in exports-old, and what does it need? Nobody has said, so it can't be moved or deleted.
  What it holds:     4.8 MB, in 8 files
  Why it asks now:   if this needn't be kept, or needn't be quick to read, there may be nothing to buy
  Who can say:       whoever owns it
To answer it: ./capacity-demo answer exports-old
```

That command asks you four short questions. Here is one set of answers, given all at once:

```bash
./capacity-demo answer exports-old --owner finance --what "Old exports, which the accountants open every month." --keep "1 year" --quick yes
```

```
Recorded: exports-old belongs to finance
What it needs: keep for 1 year, and quick to read all that time.
It is in the catalogue now, so nobody is asked again.
```

So it has to stay where it is, and only now is there something to buy:

```
It proposes: buy 10.0 MB more storage, so the disk holds 50.0 MB.
  Why that much:     44.0 MB keeps a tenth free for the next year, and it is sold 10.0 MB at a time
  What it costs:     £1.00 more a month: £5.00 instead of £4.00 (the prices are invented)
  What came first:   79.3 MB deleted, and 8.0 MB moved to slower storage
  Who must agree:    you, in charge of the system
To approve it: ./capacity-demo approve buy-disk-of-50-mb
```

```bash
./capacity-demo approve buy-disk-of-50-mb
```

```bash
./capacity-demo until 2027-09-30
```

Every report arrives, to the last night there is. `./capacity-demo decisions` shows the few things you were asked, and what
was done without asking:

```
After the night of Thu 03 Dec 2026, you approved delete-working-copies-to-2026-11-26, as reporting.
  Deleted:     the working copies for 57 nights
  Room:        17.8 MB promised, 17.8 MB made
  Disk full:   Thu 24 Dec 2026 before, Fri 05 Feb 2027 after
After the night of Sat 13 Feb 2027, you approved move-orders-to-2026-11-15.
  Moved:       the orders for 46 nights
  Room:        4.7 MB promised, 4.7 MB made
  Disk full:   Fri 19 Mar 2027 before, Sun 04 Apr 2027 after
After the night of Thu 18 Mar 2027, you said what exports-old needs, for finance.
  It needs:    keep for 1 year, and quick to read all that time
After the night of Thu 18 Mar 2027, you approved buy-disk-of-50-mb.
  Bought:      10.0 MB more storage
  Room:        10.0 MB promised, 10.0 MB made
  Disk full:   not within a year before, nor after

Done without asking, as approved in advance:
  deleted the working copies for 301 nights, 245.0 MB, in 246 goes
  moved the orders for 229 nights, 54.7 MB, in 229 goes
```

Had you said that `exports-old` needn't be quick to read (`--quick no`), it would have moved to slower storage, and
nothing would have been bought.

## Or do nothing, and see if it was right

Start again from the first night with `./capacity-demo down`, and leave the governor's warning alone:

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
| Buying: the disk then takes 50 MB | The prices. Nothing is paid |
| The measurements, the forecast, and whether the report arrived | The dates: months of nights run in seconds |
