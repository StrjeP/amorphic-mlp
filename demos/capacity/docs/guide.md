# The capacity demo: a step-by-step guide

You have just taken charge of a system that works. Every night the shops' orders arrive, and by 07:00 there is a sales
report. The disk it runs on is slowly filling, and nobody is looking.

New here? [The demo's short page](../README.md) takes five minutes, and says what this is about.

This guide takes you through a simulated year, one command at a time. You will see the system:

1. measure the disk, and name the night it will be full, three weeks ahead;
2. delete what nobody needs to keep, once its owner agrees;
3. move what needn't be quick to read to cheaper storage;
4. ask about the one folder nobody has ever described;
5. buy a little more storage, last of all.

A [second story](#a-second-story-running-short-of-memory) then does the same for memory.

Allow about 20 minutes for the first story, or four for the [narrated tours](#the-short-version-two-narrated-tours). Every output below is real,
captured on 13 December 2026. The orders are made up the same way every time, so your figures will match. For the why
behind it, read [the deep dive](deep-dive.md) or [the article](article.md).

## Words you will see in the output

You don't need to learn these now: come back when you meet one.

| Word | What it means here |
|---|---|
| **governor** | The part of the system that watches for a shortage and proposes what to do. A person approves it |
| **working copies** | Files made on the way to the report, such as the orders with the duplicates taken out |
| **owner** | The team that looks after a kind of data and says what it needs, such as `reporting` or `finance` |
| **specification** | What the owner has said: how long the data is kept, how long it must be quick to read, whether it can be made again |
| **catalogue** | Where all of that is written down, with everything the system runs |
| **slower storage** | Cheaper than the disk, and each file takes 0.2 seconds longer to come |
| **reserve**, **release** | Keep a night from being deleted; let it go again |
| **in goes** | How many times something was done: "17 goes" is on 17 nights |

## Before you start

You need **Java 21**, **curl** and **jq**, and port **8400** free (set `APP_PORT` to use another). There is no Docker
and no cloud account. Run every command from the top of the repository.

The first command builds the app and starts it, which takes a minute or two the first time.

## The short version: two narrated tours

Two short tours tell this first story, in about two minutes each. The first covers parts 1 to 4, and the second parts 5 to 7:

```bash
./capacity-demo tour
```

```bash
./capacity-demo tour ask
```

There is less to read in them. You approve each proposal by pressing Enter, and answer one question
yourself. Every tour starts afresh, and the detail goes to `demos/capacity/run/.run/tour.log`.

Before following the rest of this guide, stop the last one and clear what it recorded. The next command starts afresh:

```bash
./capacity-demo down
```

## 1. A night, and its report

```bash
./capacity-demo run
```

```text
The night of Thu 01 Oct 2026
The report arrived. Sales by region:

  day         region      orders  sales
  2026-10-01  East        413     26164.05
  2026-10-01  North       364     22361.78
  2026-10-01  Scotland    432     27503.49
  2026-10-01  South West  498     30105.27
  2026-10-01  Wales       330     20582.62
```

Five regions, one report, and it arrived on time. Now run every night up to 3 December:

```bash
./capacity-demo until 2026-12-03
```

```text
63 nights run: Fri 02 Oct 2026 to Thu 03 Dec 2026
The report arrived every morning.
```

Nothing looks wrong.

## 2. See it coming

```bash
./capacity-demo forecast
```

```text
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

It proposes: delete the working copies for 57 nights, Thu 01 Oct 2026 to Thu 26 Nov 2026.
  Room it makes:     17.8 MB
  The disk would be: full on the night of Fri 05 Feb 2027 instead
  In use:            none of them, as far as anyone has said
  Can it be undone:  no, but they can be made again from the orders
  Who must agree:    reporting, who owns the data
To approve it: ./capacity-demo approve delete-working-copies-to-2026-11-26
To approve this kind of change from now on: add --always
```

The forecast is a straight line through the last 14 nights, which you can check with a ruler. The governor speaks up
when the disk would be full within 21 nights. Both numbers are in
[governor-rules.yaml](../run/governor-rules.yaml).

## 3. What each kind of data needs

The usual answer is a bigger disk. But each kind of data says what it needs in the
[catalogue](../run/catalogue.yaml): how long it is kept, how long it must be quick to read, and whether it
can be made again. What may be done with it follows from that:

```bash
./capacity-demo data
```

```text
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

## 4. Delete what nobody needs

Nothing is deleted while anything uses it. Say you are still checking one night by hand. Reserve it:

```bash
./capacity-demo reserve working-copies 2026-11-10 "still checking it"
```

```text
Reserved: the working-copies for 2026-11-10 won't be deleted until you release them.
```

Then see what the governor proposes:

```bash
./capacity-demo disk
```

```text
It proposes: delete the working copies for 56 nights, Thu 01 Oct 2026 to Thu 26 Nov 2026.
  Room it makes:     17.5 MB
  The disk would be: full on the night of Thu 04 Feb 2027 instead
  In use:            1 night left out
                     Tue 10 Nov 2026: you, still checking it
  Can it be undone:  no, but they can be made again from the orders
  Who must agree:    reporting, who owns the data
To approve it: ./capacity-demo approve delete-working-copies-to-2026-11-26
To approve this kind of change from now on: add --always
```

The reporting team own this data, and here you answer for them, so you can say yes. There will be more of these every week, so add `--always` to say yes
to this kind of change from now on. The same checks run every time, and whatever is in use is left alone:

```bash
./capacity-demo approve delete-working-copies-to-2026-11-26 --always
```

```text
Deleted: the working copies for 56 nights
Approved by you, as reporting, who owns the data.
Room promised: 17.5 MB. Room made: 17.5 MB, as it promised.
Left alone: Tue 10 Nov 2026 (you: still checking it)
From now on this is done without asking, whenever room is needed, with the same checks each time.
To be asked again: ./capacity-demo ask-again delete-working-copies

The disk: 13.8 MB of 40.0 MB used, 26.2 MB free
  [#################.................................]

  orders              6.5 MB  448 files
  exports-old         4.8 MB  8 files
  working-copies      2.5 MB  24 files
  daily-sales-report  0.0 MB  64 files

The governor
Nothing for you to do. With what you have approved in advance, the disk is full on the night of Thu 12 Aug 2027, 252 nights away.

Approved in advance:
  delete the working copies once they needn't be kept (you, since Thu 03 Dec 2026)
```

A night that was deleted still says what became of it:

```bash
./capacity-demo read working-copies 2026-10-01
```

```text
The working copies for Thu 01 Oct 2026
It isn't here any more.
Deleted after the night of Thu 03 Dec 2026, approved by you as reporting.
It was 3 files, 313 KB.
It can be made again from the orders of the same night, which are still here.
```

You finish checking, so let the reserved night go:

```bash
./capacity-demo release working-copies 2026-11-10
```

```text
Released: the working-copies for 2026-11-10 may be deleted once they needn't be kept.
```

Then let Christmas come:

```bash
./capacity-demo until 2026-12-25
```

```text
22 nights run: Fri 04 Dec 2026 to Fri 25 Dec 2026
The report arrived every morning.
```

Christmas Eve was the night that would have failed.

## 5. Move what needn't be quick

On 25 January twelve more shops open, and three times as many orders arrive each night.

```bash
./capacity-demo until 2027-02-13
```

```text
50 nights run: Sat 26 Dec 2026 to Sat 13 Feb 2027
The report arrived every morning.

Done without asking, as approved in advance:
  deleted the working copies for 73 nights, 31.0 MB, in 17 goes

The disk: 29.0 MB of 40.0 MB used, 11.0 MB free
  [####################################..............]

  orders              17.7 MB  1192 files
  working-copies      6.5 MB   21 files
  exports-old         4.8 MB   8 files
  daily-sales-report  0.0 MB   136 files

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

Orders must be kept for seven years, so they can't be deleted. But after 90 days they needn't be quick to read. Moving
loses nothing, so it is for whoever is in charge to approve. That is you:

```bash
./capacity-demo approve move-orders-to-2026-11-15 --always
```

```text
Moved to slower storage: the orders for 46 nights
Approved by you, in charge of the system.
Room promised: 4.7 MB. Room made: 4.7 MB, as it promised.
From now on this is done without asking, whenever room is needed, with the same checks each time.
To be asked again: ./capacity-demo ask-again move-orders
Every copy was checked against its original before the original was removed.
To bring them back: ./capacity-demo undo move-orders-to-2026-11-15
```

Anyone who asks for an old night still gets it by the same name, only more slowly:

```bash
./capacity-demo read orders 2026-10-01
```

```text
The orders for Thu 01 Oct 2026
It has moved to slower storage, so its 7 files took 1.4 seconds to come.
It is exactly the same as the day it moved.
orders/2026-10-01/bristol.csv, 301 lines:
  order_id,shop,customer_id,ordered_on,amount
  BRI-20261001-0001,bristol,C0051,2026-10-01,114.06
  BRI-20261001-0002,bristol,C0331,2026-10-01,9.38
...
```

Each night is copied, its copy is checked, its name is pointed at the copy, and only then does the original go. That
order isn't written down anywhere. Each step says in the catalogue what must be true before it runs, and the planner,
the part of the system that works out how to get something done, finds the order from that.

## 6. Nobody has said

```bash
./capacity-demo until 2027-03-18
```

```text
The governor
Less than a tenth of the disk will be free on the night of Thu 08 Apr 2027, 21 nights away.
That is after deleting and moving all that the data's owners allow.

Approved in advance:
  delete the working copies once they needn't be kept (you, since Thu 03 Dec 2026)
  move the orders once they needn't be quick to read (you, since Sat 13 Feb 2027)

It asks: what is in exports-old, and what does it need? Nobody has said, so it can't be moved or deleted.
  What it holds:     4.8 MB, in 8 files
  Why it asks now:   if this needn't be kept, or needn't be quick to read, there may be nothing to buy
  Who can say:       whoever owns it
To answer it: ./capacity-demo answer exports-old
```

Nobody has ever said what `exports-old` is, so it has been left alone all year. Now it matters, so the governor asks. You
find out that the files belong to finance, who must keep them for a year and open them every month:

```bash
./capacity-demo answer exports-old --owner finance --what "Old exports. The accountants open them every month." --keep "1 year" --quick yes
```

```text
Recorded: exports-old belongs to finance
What it needs: keep for 1 year, and quick to read all that time.
It is in the catalogue now, so nobody is asked again.

The governor
Less than a tenth of the disk will be free on the night of Thu 08 Apr 2027, 21 nights away.
That is after deleting and moving all that the data's owners allow.

Approved in advance:
  delete the working copies once they needn't be kept (you, since Thu 03 Dec 2026)
  move the orders once they needn't be quick to read (you, since Sat 13 Feb 2027)

It proposes: buy 10.0 MB more storage, so the disk holds 50.0 MB.
  Why that much:     44.0 MB keeps a tenth free for the next year, and it is sold 10.0 MB at a time
  What it costs:     £1.00 more a month: £5.00 instead of £4.00 (the prices are invented)
  What came first:   79.3 MB deleted, and 8.0 MB moved to slower storage
  Who must agree:    you, in charge of the system
To approve it: ./capacity-demo approve buy-disk-of-50-mb
```

Leave out everything after `exports-old`, and it asks you for each answer in turn.

## 7. Buy, last of all

So the old exports have to stay where they are, and only now is there something to buy. That is the proposal at the end
of the last output. The prices are invented, and nothing is paid:

```bash
./capacity-demo approve buy-disk-of-50-mb
```

```text
Bought: 10.0 MB more storage
Approved by you, in charge of the system.
The catalogue now says the disk holds more, and so it does. Nothing was paid: the prices are invented.
```

Run the rest of the year:

```bash
./capacity-demo until 2027-09-30
```

```text
196 nights run: Fri 19 Mar 2027 to Thu 30 Sep 2027
The report arrived every morning.

Done without asking, as approved in advance:
  deleted the working copies for 196 nights, 183.5 MB, in 196 goes
  moved the orders for 196 nights, 51.3 MB, in 196 goes

The disk: 38.4 MB of 50.0 MB used, 11.6 MB free
  [######################################............]

  orders              26.9 MB  1710 files
  working-copies      6.6 MB   21 files
  exports-old         4.8 MB   8 files
  daily-sales-report  0.1 MB   365 files

On slower storage, off the disk: 59.3 MB (orders)

The governor
Nothing for you to do. With what you have approved in advance, the disk doesn't fill within a year.

Approved in advance:
  delete the working copies once they needn't be kept (you, since Thu 03 Dec 2026)
  move the orders once they needn't be quick to read (you, since Sat 13 Feb 2027)
```

A report every morning, for 365 nights. And this is everything you were asked:

```bash
./capacity-demo decisions
```

```text
After the night of Thu 03 Dec 2026, you approved delete-working-copies-to-2026-11-26, as reporting.
  Deleted:     the working copies for 56 nights, leaving 1 in use
  Room:        17.5 MB promised, 17.5 MB made
  Disk full:   Thu 24 Dec 2026 before, Thu 04 Feb 2027 after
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
  deleted the working copies for 302 nights, 245.3 MB, in 246 goes
  moved the orders for 229 nights, 54.7 MB, in 229 goes
```

## Try it differently

**Answer the question the other way.** In step 6, say `--quick no`. The old exports then move to slower storage, and
there is nothing to buy. `./capacity-demo tour ask --quick no` shows it too.

**Be asked every time.** Leave out `--always`, and the governor asks for each change. Once the shops open, that is nearly
every night. You can also take back what you approved:

```bash
./capacity-demo ask-again move-orders
```

It stops by itself if the data's owner or specification changes, because that isn't what you said yes to.

**Bring back what moved,** if the disk has room for it:

```bash
./capacity-demo undo move-orders-to-2026-11-15
```

**Do nothing, and see if the warning was right.** Start afresh, and approve nothing:

```bash
./capacity-demo down
```

```bash
./capacity-demo until 2026-12-24
```

```text
85 nights run: Thu 01 Oct 2026 to Thu 24 Dec 2026
The report arrived after 84 of them, and not after the other 1.
The first to fail was the night of Thu 24 Dec 2026.
Why: step 'remove-duplicates': the disk is full: working-copies/2026-12-24/without-duplicates.csv needs 99 KB and 67 KB is free

The disk: 39.9 MB of 40.0 MB used, 0.1 MB free
  [#################################################.]

  working-copies      26.5 MB  253 files
  orders              8.6 MB   595 files
  exports-old         4.8 MB   8 files
  daily-sales-report  0.0 MB   84 files

The governor
The disk is full. The first warning came after the night of Thu 03 Dec 2026, and named Thu 24 Dec 2026.
What that stops: the daily sales report, due by 07:00 each morning.

It proposes: delete the working copies for 78 nights, Thu 01 Oct 2026 to Thu 17 Dec 2026.
  Room it makes:     24.5 MB
  The disk would be: full on the night of Mon 22 Feb 2027 instead
  In use:            none of them, as far as anyone has said
  Can it be undone:  no, but they can be made again from the orders
  Who must agree:    reporting, who owns the data
To approve it: ./capacity-demo approve delete-working-copies-to-2026-12-17
To approve this kind of change from now on: add --always
```

From the next night there isn't room even to keep the shops' orders.

## A second story: running short of memory

A disk can be made bigger. Memory can't be added to a program that is already running, so the program has to be
replaced, and the new one should prove itself first. Every output here was captured on 14 December 2026, and some show
only the part that matters. Your memory figures may differ by up to 1 MB or so,
since they are measured.

For the short version, about two minutes long:

```bash
./capacity-demo tour memory
```

To do it by hand, start afresh, and run the first story's nights quickly up to 13 February 2027:

```bash
./capacity-demo down
```

```bash
./capacity-demo until 2026-12-03
```

```bash
./capacity-demo approve delete-working-copies-to-2026-11-26 --always
```

```bash
./capacity-demo until 2027-02-13
```

```bash
./capacity-demo approve move-orders-to-2026-11-15 --always
```

```bash
./capacity-demo answer exports-old --owner finance --what "Old exports. Hardly anyone opens them." --keep "1 year" --quick no
```

### 8. One more report

Twelve more shops are open, and marketing asks for one more report each morning: what each customer has spent over the
last 90 days.

```bash
./capacity-demo start customer-spend
```

```text
Started: the customers' report
From the night of Sun 14 Feb 2027, marketing gets one more report each morning: what each customer has
spent over the last 90 days. Its program reads all 90 days at once, and may use 160.0 MB of memory.
```

```bash
./capacity-demo run
```

```text
The customers' report arrived too, from 90 nights of orders. Its program held 87.9 MB of memory.
The five who spent most:

  customer_id  orders  spent
  C0121        741     45985.72
  C0107        718     45859.26
  C0223        722     45759.11
  C0029        745     45700.84
  C0068        698     45056.09
```

The limit is real. The report is made by a separate program, started each night, and Java stops it if it needs more.
How much it may use is in the [catalogue](../run/catalogue.yaml).

### 9. See it coming

```bash
./capacity-demo until 2027-03-08
```

```bash
./capacity-demo memory
```

```text
The customers' report's memory: # measured, - forecast

  Sun 14 Feb 2027  87.9 MB   |#####################
  Sun 21 Feb 2027  96.8 MB   |########################
  Sun 28 Feb 2027  104.6 MB  |##########################
  Sun 07 Mar 2027  113.1 MB  |############################
  Mon 08 Mar 2027  116.4 MB  |#############################
  Mon 15 Mar 2027  125.7 MB  |-------------------------------
  Mon 22 Mar 2027  134.9 MB  |---------------------------------
  Mon 29 Mar 2027  144.2 MB  |------------------------------------  less than a tenth free

The program may use 160.0 MB, the full width.

The governor, on the customers' report's memory
Less than a tenth of its memory will be free on the night of Mon 29 Mar 2027, 21 nights away.
Soon after that the program runs out, and no report is made.
What that stops: the customers' report, due by 07:00. The sales report doesn't share its memory.
What this rests on: the last 14 nights, each needing 1.3 MB more than the one before.

It proposes: try a leaner program beside the one in use, for 7 nights.
It makes the same report, but reads one order at a time instead of all 90 days at once.
  What changes now:  nothing. The report still comes from the program in use
  What it costs:     nothing more
To approve it: ./capacity-demo approve try-leaner-program
To say no: ./capacity-demo decline try-leaner-program
```

Each night the oldest of the 90 days drops out and a new one comes in, with three times as many orders. The governor names
the night when too little is left to be safe. The program fails some nights after that, and nobody can say which to the
day, because Java can't use the very last of its memory.

The memory is measured from a real program, so your figures may differ a little, and yours may name 30 March. That is still
22 nights away, and the governor speaks up at 21, so it proposes nothing yet. Run one more night (`./capacity-demo until
2027-03-09`), and end the trial a day later too, on 16 March.

### 10. Try the cheapest way out beside it

There is another version of the program, which reads one order at a time. It should make the same report with far less
memory, but that is only a claim. Let it run beside the one in use:

```bash
./capacity-demo approve try-leaner-program
```

```text
On trial: the leaner program.
Each night from tonight it makes the report too, and the two are compared. People still get the report from the program in use.
```

```bash
./capacity-demo until 2027-03-15
```

```bash
./capacity-demo memory
```

```text
On trial: the leaner program, beside the one in use.
  Same report:       7 nights, and it needed 7
  Memory it held:    4.2 MB at most; the one in use held 125.0 MB

It proposes: let the leaner program take over.
  What it rests on:  7 nights, and the same report every time
  Memory it held:    4.2 MB at most; the one in use held 125.0 MB
  What it costs:     nothing more
To approve it: ./capacity-demo approve switch-to-leaner-program
To say no: ./capacity-demo decline switch-to-leaner-program
```

Had one night's report been different, the governor would have stopped the trial itself.

### 11. Let it take over

```bash
./capacity-demo approve switch-to-leaner-program
```

```text
Taken over: the leaner program makes the report from tonight.
The other one has stopped. The catalogue records who approved it.

The governor, on the customers' report's memory
Nothing to do. It isn't growing.
```

Now let the night pass that would have failed, 12 April. The old exports may be slow to read, so when the disk needs
the room, the governor proposes moving them:

```bash
./capacity-demo until 2027-03-18
```

```bash
./capacity-demo approve move-exports-old-to-export-08
```

```bash
./capacity-demo until 2027-04-30
```

```text
43 nights run: Fri 19 Mar 2027 to Fri 30 Apr 2027
The report arrived every morning.

The customers' report arrived every morning too.
```

```bash
./capacity-demo memory
```

```text
The program may use 160.0 MB, the full width.

The governor, on the customers' report's memory
Nothing to do. It isn't growing.
```

And the decisions, with what each one rested on:

```bash
./capacity-demo decisions
```

```text
The customers' report's program:
After the night of Mon 08 Mar 2027, you approved a trial of the leaner program.
After the night of Mon 15 Mar 2027, you approved that the leaner program takes over.
  Compared:    7 nights with the same report. It held 4.2 MB at most; the other held 125.0 MB
```

### Try the second story differently

Each of these starts from step 9, so start afresh and come back to it.

**Say no, and see the next way out.** The governor then offers the same program with more memory:

```bash
./capacity-demo decline try-leaner-program "I would rather keep the program we know"
```

```text
It proposes: try a bigger program beside the one in use, for 7 nights.
It is the same program, with 200.0 MB of memory. Memory can't be added to a running program, so this is a replacement.
  What changes now:  nothing. The report still comes from the program in use
  Why that much:     196.9 MB leaves a tenth free once all 90 days are as busy as the last week
  What it costs:     £2.00 more a month: £10.00 instead of £8.00 (the prices are invented)
To approve it: ./capacity-demo approve try-bigger-program
To say no: ./capacity-demo decline try-bigger-program
```

It has the same seven-night trial. Approve that, run seven nights, and then approve `switch-to-bigger-program`. By 31 May
it holds 178.0 MB, and has stopped growing.

**Do nothing, and see if the warning was right.** Approve nothing more, and carry on:

```bash
./capacity-demo until 2027-04-13
```

```text
36 nights run: Tue 09 Mar 2027 to Tue 13 Apr 2027
The report arrived every morning.

The customers' report arrived after 34 of 36 nights.
The first to fail was the night of Mon 12 Apr 2027.
Why: step 'total': the program ran out of memory: it may use 160 MB, and needed more
```

```bash
./capacity-demo memory
```

```text
The governor, on the customers' report's memory
The program has run out of memory every night since Mon 12 Apr 2027, so no report was made.
The first warning came after the night of Mon 08 Mar 2027, and named Mon 29 Mar 2027.
What that stops: the customers' report, due by 07:00. The sales report doesn't share its memory.

It proposes: let the leaner program take over now.
It makes the same report, but reads one order at a time instead of all 90 days at once.
  What it rests on:  no nights compared. The one in use makes no report now, so there is nothing to compare with
  What it costs:     nothing more
To approve it: ./capacity-demo approve switch-to-leaner-program
To say no: ./capacity-demo decline switch-to-leaner-program
```

With no report to compare with, a trial would show nothing. So it proposes the switch at once, and says so.

## When you're done

This stops the app and removes everything the demo wrote:

```bash
./capacity-demo down
```

## What is real

| Real | Made up |
|---|---|
| The files, and every read and write | The shops, their customers and their orders |
| The limits: a write that doesn't fit fails, and a program that needs too much memory is stopped | The size of the disk, 40 MB, small on purpose |
| Buying: the disk then takes 50 MB | The prices. Nothing is paid |
| The measurements, the forecast, and whether the report arrived | The dates: a year of nights runs in about a minute |

## Where next

- **Why it works this way:** [the article](article.md)
- **Every command and file:** [the demo in detail](details.md)
- **The next demo:** [Patched by Friday](../../forced-change/docs/guide.md), where a change has to be made by a date
