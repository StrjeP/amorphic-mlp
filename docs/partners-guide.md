# The data pipeline demo, act 2: a step-by-step guide

This guide takes you through act 2, "Work you don't run", on your own machine, one step at a time. In
[act 1](pipeline-guide.md) every step of a nightly pipeline was yours: it ran in your app, that night, and told you what
it did. Now the six shops sell books, and what they expect of you rests on other people. Publishers send you lists when it
suits them. A wholesaler takes a week to deliver. An accountant takes your figures away and brings back numbers you
couldn't have made.

You can't see inside any of them, and you can't run them again. You are still expected to deliver. Over five simulated weeks
you will:

1. see what is expected, and of whom;
2. order books, and follow the order for longer than any night's run;
3. hear on Monday that Friday can't be met, and choose what to do;
4. notice a list that didn't come, and a box that came one short;
5. ask what a withdrawn book touches;
6. send figures out to an accountant, and check what comes back;
7. meet a new request from data you already keep;
8. see every expectation at once, and ask which couldn't be met without the wholesaler.

Allow about 30 minutes, or eight for the [narrated tour](#the-short-version-a-narrated-tour). You don't need to have done
act 1. Every output below is real, captured from a fresh clone on 2026-12-21, and `...` marks lines left out. The
sample data is the same on every machine, so your figures will match; only the clock times of decisions differ.

**Days are simulated.** Each night runs at 02:00, and the post is opened at 06:00. The people outside are made up, and
played by a program of their own, which sees only what is posted to it.

For the why behind it, read [the article](articles/work-you-dont-run.md) or [the plan](history/pipeline-partners-plan.md). For the full reference, see
[the demo in detail](../pipeline-demo-env/DETAILS.md).

## Before you start

You need:

- **Java 21** on the PATH. There is no Docker in this demo.
- **git**, **curl**, **jq** and **python3**.
- **[uv](https://docs.astral.sh/uv/)**, for the questions in steps 5 and 8. It fetches the one Python library they use.
- Free port **8200**. Set `APP_PORT` to use another.

```bash
git clone https://github.com/StrjeP/amorphic-mlp.git
```

```bash
cd amorphic-mlp/pipeline-demo-env
```

Every command here runs from that directory. The first one builds the app, which takes a minute or two.

**This starts from a fresh run.** If you have a run from act 1, `./demo down` stops it and removes what it wrote.

## The short version: a narrated tour

```bash
./demo tour partners
```

The tour tells the same story in plain words, pausing for you to approve what is proposed, and following your answer
when an order can't all come in time (`--no-pause` approves everything). It ends:

```text
What just happened
      What was expected                            What we knew, and how
  1   both suppliers' first lists                  in, and every row read
  2   240 copies ordered, expected by Friday       nobody has said anything yet
  3   Friday met, by buying 80 elsewhere           in danger on Monday, settled on Monday
  4   a missing list, and a box one short          noticed by us; nobody told us
  5   an order for a withdrawn book, cancelled     found by asking what it touches
  6   February's VAT, for six shops                sent back once; two names behind it
  7   the month's popular books, sent out          one step, over data kept already
  8   every expectation, on one page                and who each one rests on
```

Run `./demo down` before following the rest, so you start fresh.

## 1. What is expected, and of whom?

Build and start the app:

```bash
./demo up
```

Run one night. The report is the one from act 1. From February the shops' files also say which book was sold:

```bash
./demo night 2027-02-01
```

```text
Night 2027-02-01: live 2027-02-01.1 by daily-sales-report@1.1.
```

Now start the books. A new team, Stock, adds up each night's sales by book, and the people outside are asked for what we
need from them:

```bash
./demo books
```

```text
Sales by book, a second outcome from the same orders
From February 2027 the shops' files say which book was sold. A new team, Stock, adds up each night's sales by
shop and book.

Published:
  change 58: pkg:schema/sales-by-book@1.0
  change 59: pkg:pipeline/stock-sum-by-book
  change 60: pkg:pipeline/stock-sum-by-book@1.0?lang=java
  change 61: pkg:location/sales-by-book
  change 62: pkg:outcome/sales-by-book@1.0

The planner made the recipe: cleaning-dedupe, then stock-sum-by-book, in one pass.
It starts from the orders Intake has already checked and staged for the sales report, so nothing is landed or
checked twice. It runs once the report is out, and can't hold it up.
...
```

```bash
./demo expectations
```

```text
What is expected, on the morning of Tuesday 2 February
Made here, every night. For the night of 2027-02-01:
  The daily sales report  met
  Sales by book           met

Resting on other people:
  The book list is current, for Monday 8 February: waiting for Tern and Thistle and Quillmark
    Tern and Thistle's list: waiting, due Monday 8 February
    Quillmark's list: waiting, due Monday 8 February
  Met:
    The book list is current, for Monday 1 February

Until a new list comes, the last one is used:
  Tern and Thistle's books are as of Monday 1 February
  Quillmark's books are as of Monday 1 February
```

**What you want to be true is an outcome**, such as "the book list is current". **What done properly means, and by when,
is its expectation.** Two suppliers owe us a list every Monday. Nothing of ours can make those lists. All we can do is
say what we expect, and notice.

## 2. An order that outlives the night

Run on to Friday. A popular book is running low:

```bash
./demo nights 2027-02-02 2027-02-05
```

```text
...
  The governor proposes order-BK-017-1: The Long Letter (BK-017) is running low in 4 shops. Buying 240 copies
    from the wholesaler puts enough of it in the shops by Friday 12 February. See ./demo propose.
```

```bash
./demo propose
```

```text
Proposal order-BK-017-1: order shelves-stocked@1.0
The Long Letter (BK-017) is running low in 4 shops. Buying 240 copies from the wholesaler puts enough of it
in the shops by Friday 12 February.

Evidence:
  - after the night of 2027-02-05, left: york 12, bristol 14, glasgow 15, norwich 15; each wants at least 16
  - 240 copies, 40 for each of 6 shops, at £4.79: £1149.60

Waiting for any one person to approve: it spends money, and the shops will expect the books.

Approve with: ./demo approve order-BK-017-1
```

Buying spends money, so it waits for a person:

```bash
./demo approve order-BK-017-1
```

```text
Approving order-BK-017-1

2026-12-21 14:57:20 you: order shelves-stocked@1.0. The Long Letter (BK-017) is running low in 4 shops.
Buying 240 copies from the wholesaler puts enough of it in the shops by Friday 12 February.
  Evidence: after the night of 2027-02-05, left: york 12, bristol 14, glasgow 15, norwich 15; each wants at
least 16; 240 copies, 40 for each of 6 shops, at £4.79: £1149.60.
```

```bash
./demo expectations
```

```text
...
Resting on other people:
  The book list is current, for Monday 8 February: waiting for Tern and Thistle and Quillmark
    Tern and Thistle's list: waiting, due Monday 8 February
    Quillmark's list: waiting, due Monday 8 February
  Enough of The Long Letter in every shop, for Friday 12 February: waiting for the wholesaler
    Order BK-017-1, 240 copies of The Long Letter: waiting, due Friday 12 February
      to hear that it is confirmed by Monday 8 February 18:00
      to hear that it is sent by Wednesday 10 February 18:00
...
```

The shops expect only the Friday. The other two dates are worked back from it, so silence is noticed on Monday and
not on Friday.

Each night is over in seconds, and this will take a week. Try stopping the app halfway:

```bash
kill "$(cat .run/app.pid)"
```

```bash
./demo up
```

`./demo expectations` says the same as before. The order was written down before it was sent, so nothing is lost and the
wholesaler is not asked twice.

## 3. 160 of 240

```bash
./demo nights 2027-02-06 2027-02-07
```

```text
...
  Monday 8 February, 06:00: in the post, Tern and Thistle's list for Monday 8 February, the wholesaler's word
    that order BK-017-1 is confirmed: 160 copies, here on Friday 12 February, and 80 on Monday 22 February; Order
    BK-017-1, 240 copies of The Long Letter, is in danger: the wholesaler can send 160 of the 240 by Friday 12
    February, and the other 80 on Monday 22 February.
  The governor proposes new-date-BK-017-1: The wholesaler can send 160 of the 240 by Friday 12 February, and
    the other 80 on Monday 22 February. This gives the shops a new date, Monday 22 February in place of Friday 12
    February, and costs no more. See ./demo propose.
  The governor proposes buy-elsewhere-BK-017-1: The wholesaler can send 160 of the 240 by Friday 12 February,
    and the other 80 on Monday 22 February. This keeps Friday 12 February, by buying the other 80 from the other
    wholesaler for more. See ./demo propose.
```

It is Monday. Nothing is late, and nothing has failed, but Friday can't be met and you know it today:

```bash
./demo progress
```

```text
How far each has got, on the morning of Monday 8 February
                                                 new  started  running  complete  success   the expectation
Made here, last night:
The daily sales report                           ●────●────────●────────●─────────●     met
Sales by book                                    ●────●────────●────────●─────────●     met
Resting on other people, or on a day to come:
The book list is current                                                                on track, due Mon 8 Feb
  Tern and Thistle's list                        ●────●─────────────────●─────────●     met
  Quillmark's list                               ●────●                                 on track
Enough of The Long Letter in every shop                                                 IN DANGER, due Fri 12 Feb
  Order BK-017-1, 240 copies of The Long Letter  ●────●────────●                        IN DANGER

Left out: 1 that was over more than a week before.

● a state we saw   ─ one passed that nobody told us of   ✗ failed
Complete is their word, or the thing itself arriving. Success is our own check.
One of them, day by day: ./demo progress <name>
```

Two things are followed here, each with states of its own. On the left is **the work**: new, started, running, complete,
and then success or failed. On the right is **the expectation**: on track, in danger, late, and then met, not met or
called off. They move apart, as they have here: the wholesaler is getting on with the order, and the expectation it serves
is in danger. How many states of the work we see depends on who does it. Our own steps show every one. A supplier's list shows
nothing between being asked for and arriving.

`./demo propose`
shows both ways out with their evidence. Approving either closes the other. This guide buys the rest elsewhere:

```bash
./demo approve buy-elsewhere-BK-017-1
```

```text
Approving buy-elsewhere-BK-017-1

2026-12-21 14:57:23 you: buy-elsewhere shelves-stocked@1.0. The wholesaler can send 160 of the 240 by Friday
12 February, and the other 80 on Monday 22 February. This keeps Friday 12 February, by buying the other 80
from the other wholesaler for more.
  Evidence: without the rest, york has 9, norwich has 9 after the night of 2027-02-07; 80 copies at £5.99:
£479.20, £96.00 more than the wholesaler would charge.
```

```bash
./demo expectations
```

```text
...
  Enough of The Long Letter in every shop, for Friday 12 February: waiting for the wholesaler and the other wholesaler
    Order BK-017-1, 160 copies of The Long Letter: waiting, due Friday 12 February
      was 240 copies, until you agreed to change it on Monday 8 February
      told it is confirmed, Monday 8 February: 160 copies, here on Friday 12 February, and 80 on Monday 22 February
      to hear that it is sent by Wednesday 10 February 18:00
    Order BK-017-2, 80 copies of The Long Letter: waiting, due Friday 12 February
      to hear that it is confirmed by Wednesday 10 February 18:00
      to hear that it is sent by Thursday 11 February 18:00
...
```

One expectation is now two orders, and the record shows what it was, who changed it, and when.

If you choose `new-date-BK-017-1` instead, the shops expect the rest on Monday 22 February, the figures in step 6 differ
for York and Norwich, and the order in step 8 is `order-BK-017-2`.

## 4. What didn't come, and what came short

```bash
./demo nights 2027-02-08 2027-02-08
```

```text
...
  Tuesday 9 February, 06:00: in the post, the other wholesaler's word that order BK-017-2 is confirmed: 80
    copies, here on Thursday 11 February; Quillmark's list for Monday 8 February hasn't come, so Quillmark has
    been chased.
```

Quillmark sent no list on Monday. No step failed, because no step of ours makes it. What noticed was the expectation. It
knows who, and since when, and it has chased them:

```bash
./demo expectations
```

```text
...
  The book list is current, for Monday 8 February: waiting for Quillmark
    Tern and Thistle's list: came Monday 8 February 05:00
    Quillmark's list: late: due Monday 8 February, chased Tuesday 9 February 06:00, needed by Friday 12 February 06:00
...
```

Until the list comes, last week's is used. The last lines of the same page say so, and so does `./demo shelves`.

```bash
./demo nights 2027-02-09 2027-02-11
```

```text
  Wednesday 10 February, 06:00: in the post, the wholesaler's word that order BK-017-1 is sent: 160 copies,
    and an invoice for £766.40, the other wholesaler's word that order BK-017-2 is sent: 80 copies, and an
    invoice for £479.20.
  Thursday 11 February, 06:00: in the post, Quillmark's list for Monday 8 February, order BK-017-2 itself: 80
    counted, as the other wholesaler said.
  Friday 12 February, 06:00: in the post, order BK-017-1 itself: 159 counted, where the wholesaler said 160.
```

**Being told is not the same as knowing.** The wholesaler said 160, and invoiced 160. We counted 159. Both are recorded,
and only the count can meet the expectation. One short is near enough, by a rule in `wholesaler.yaml`.

The same command, given a name, tells the story of one order. Complete is the wholesaler's word, and success is our own
check:

```bash
./demo progress BK-017-1
```

```text
Day by day, each morning that something had changed
Order BK-017-1, 160 copies of The Long Letter, for Friday 12 February: asked of the wholesaler
              new  started  running  complete  success   the expectation
  Sat 6 Feb   ●────●                                 on track
  Mon 8 Feb   ●────●────────●                        IN DANGER
              the wholesaler can send 160 of the 240 by Friday 12 February, and the other 80
              on Monday 22 February
  Mon 8 Feb   ●────●────────●                        on track
              now Order BK-017-1, 160 copies of The Long Letter: agreed by you
  Wed 10 Feb  ●────●────────●────────●               on track
              160 copies, and an invoice for £766.40
  Fri 12 Feb  ●────●────────●────────●─────────●     met
              159 counted, where the wholesaler said 160
```

## 5. Withdrawn while on order

Another book runs low, and is ordered on Friday 19 February:

```bash
./demo nights 2027-02-12 2027-02-18
```

```bash
./demo approve order-BK-040-1
```

```bash
./demo nights 2027-02-19 2027-02-21
```

```text
...
  Monday 22 February, 06:00: in the post, Tern and Thistle's list for Monday 22 February, Quillmark's list
    for Monday 22 February, the wholesaler's word that order BK-040-1 is confirmed: 240 copies, here on Friday 26
    February.
  The governor proposes cancel-BK-040-1: Quillmark has withdrawn A Second Orchard (BK-040) since it was
    ordered. We wouldn't order it now. Cancelling order BK-040-1 saves £1293.60, and calls off what the shops
    expect of it. See ./demo propose.
```

Its supplier has just withdrawn it. It is on shelves, on order, and in the month's figures, and nobody has the whole
picture. So ask:

```bash
./demo touches BK-040
```

```text
What A Second Orchard (BK-040) touches, on the morning of Monday 22 February
Quillmark withdrew it, by its list for Monday 22 February.

On the shelves:
  Bristol: 18 left, and no more will be ordered
  Cardiff: 19 left, and no more will be ordered
  Glasgow: 13 left, and no more will be ordered
  Leeds: 17 left, and no more will be ordered
  Norwich: 18 left, and no more will be ordered
  York: 21 left, and no more will be ordered

Expected:
  Order BK-040-1, 240 copies of A Second Orchard, for Friday 26 February: waiting
    -> the governor proposes cancel-BK-040-1
  Enough of A Second Orchard in every shop, for Friday 26 February: waiting (through order BK-040-1)

Worked out from it:
  February's sales by book, so far
  What is left on the shelves (through what each shop has)

Made again and again:
  Enough on the shelves (through what each shop has)
  The month's VAT figures, a line for each shop (through February's sales by book, so far)
```

Only the order needs anything doing. It can be cancelled until the wholesaler says it is sent:

```bash
./demo approve cancel-BK-040-1
```

```bash
./demo expectations
```

```text
...
  Called off:
    Enough of A Second Orchard in every shop, for Friday 26 February
      Order BK-040-1, 240 copies of A Second Orchard: called off Monday 22 February, since Quillmark withdrew it
...
```

An expectation called off is neither met nor missed, and nobody is chased for it.

## 6. Out to the accountant, and back

Finish February. The totals go out on the first morning of March:

```bash
./demo nights 2027-02-22 2027-02-28
```

The shops' files end there, so let the days go on without a night's run:

```bash
./demo mornings 2027-03-05
```

```text
The mornings up to Friday 5 March, with no night's files before them:
  Tuesday 2 March, 06:00: in the post, the accountant's word that February's totals are taken: they expect to
    be done on Friday 5 March.
  Friday 5 March, 06:00: in the post, February's VAT, worked out: sent back, since for leeds, the purchases
    are £191.60 where we sent £186.81.
```

The accountant had worked from the wholesaler's invoice. One copy on it, for Leeds, was never in the box. We can't check
the accountant's judgement, but we can check what it was worked from, so it went straight back with that one line. By
Tuesday it is right:

```bash
./demo mornings 2027-03-09
```

```text
The mornings up to Tuesday 9 March, with no night's files before them:
  Monday 8 March, 06:00: in the post, Tern and Thistle's list for Monday 8 March, Quillmark's list for Monday
    8 March.
  Tuesday 9 March, 06:00: in the post, February's VAT, worked out from the totals we sent.
```

The work failed on Friday, and the expectation stayed on track, because there was time to do it again:

```bash
./demo progress VAT, worked out
```

```text
Day by day, each morning that something had changed
The VAT, worked out, for Wednesday 31 March: asked of the accountant
              new  started  running  complete  success   the expectation
  Mon 1 Mar   ●────●                                 on track
  Tue 2 Mar   ●────●────────●                        on track
              they expect to be done on Friday 5 March
  Fri 5 Mar   ●────●────────●────────●─────────✗     on track
              leeds, the purchases are £191.60 where we sent £186.81
  Tue 9 Mar   ●────●─────────────────●─────────●     met (try 2)
              worked from the totals we sent
```

```bash
./demo vat
```

```text
VAT for February 2027, expected by Wednesday 31 March
Our totals went to the accountant on Monday 1 March.
Told they have them: they expect to be done on Friday 5 March.
Sent back: for leeds, the purchases are £191.60 where we sent £186.81.
Back, and worked from the totals we sent.

  shop     sales      purchases  VAT on sales  VAT on costs  to pay
  bristol  113539.82  191.60     441.17        187.60        253.57
  cardiff  115077.85  191.60     479.13        305.25        173.88
  glasgow  111644.78  191.60     456.21        544.80        owed 88.59
  leeds    114348.57  186.81     477.42        212.40        265.02
  norwich  114797.62  239.60     484.88        96.15         388.73
  york     109147.29  239.60     473.13        618.00        owed 144.87

Two names stand behind this. The sales and purchases are ours: added up from every night, and counted in. The
VAT is the accountant's word: we checked what it was worked from and that it adds up, and can't check more.
A person sends each shop's return, by Wednesday 7 April. Nothing here does.
```

Nothing here files or pays anything, and none of it is tax advice.

## 7. A new request, and no new pipeline

A site that ranks books asks how many copies of each were sold in the month:

```bash
./demo popularity
```

```text
Popular books, for Wellthumbed
A site that ranks books asks: how many copies of each book the agreed shops sold in the month?
  What may leave:       month, item, title, copies, and nothing else
  Shops that agreed:    bristol, cardiff, glasgow, leeds, norwich

Nothing has been sent. To let it go, each month: ./demo popularity agree
```

It is data leaving the building, so it waits for a person. Agree, and see how it was made:

```bash
./demo popularity agree
```

```text
Popular books, for Wellthumbed
A site that ranks books asks: how many copies of each book the agreed shops sold in the month?
  What may leave:       month, item, title, copies, and nothing else
  Shops that agreed:    bristol, cardiff, glasgow, leeds, norwich
  Agreed to by:         you

The planner started from the sales by book we keep for each night. Its plan has one step:
stock-popular-titles.
It reads none of the shops' files. Made from them again, each night would take 2 reads.

February went on Tuesday 9 March, expected by Wednesday 10 March.
46511 copies of 360 books. Not counted, and not named to them: york. The first ten:

  BK-017  The Long Letter        279
  BK-137  A Second Voyage        224
  BK-269  The Long Lighthouse    224
  BK-143  The Winter Clockmaker  221
  BK-264  A Borrowed Letter      215
  BK-185  The Amber Garden       214
  BK-069  A Second Library       213
  BK-148  An Early Field         211
  BK-200  The Harbour Migration  211
  BK-006  The Last Clockmaker    210
```

The usual answer is another pipeline over the same files. Here the planner is told what is kept already, and one step is
enough. What may leave is part of what is expected, and is checked at the door. York hasn't agreed, so it isn't counted.

## 8. Every expectation at once

The Long Letter has run low again. Order more, then look at the page from step 1, five weeks on:

```bash
./demo approve order-BK-017-3
```

```bash
./demo expectations
```

```text
What is expected, on the morning of Tuesday 9 March
Made here, every night: nothing for the last one, since the shops sent no files for it.

Resting on other people:
  The book list is current, for Monday 15 March: waiting for Tern and Thistle and Quillmark
    Tern and Thistle's list: waiting, due Monday 15 March
    Quillmark's list: waiting, due Monday 15 March
  Enough of The Long Letter in every shop, for Friday 19 March: waiting for the wholesaler
    Order BK-017-3, 240 copies of The Long Letter: waiting, due Friday 19 March
      to hear that it is confirmed by Monday 15 March 18:00
      to hear that it is sent by Wednesday 17 March 18:00
  Met:
    The book list is current, for Monday 1 February
    The book list is current, for Monday 8 February
    Enough of The Long Letter in every shop, for Friday 12 February (159 counted, where the wholesaler said 160; 80 counted, as the other wholesaler said)
    The book list is current, for Monday 15 February
    The book list is current, for Monday 22 February
    The book list is current, for Monday 1 March
    The book list is current, for Monday 8 March
    February's popular books, for Wednesday 10 March (sent to Wellthumbed)
    February's VAT figures, for Wednesday 31 March (worked from the totals we sent)
  Called off:
    Enough of A Second Orchard in every shop, for Friday 26 February
      Order BK-040-1, 240 copies of A Second Orchard: called off Monday 22 February, since Quillmark withdrew it

Until a new list comes, the last one is used:
  Tern and Thistle's books are as of Monday 8 March
  Quillmark's books are as of Monday 8 March
```

Then the last question:

```bash
./demo without the wholesaler
```

```text
If the wholesaler went away now, on the morning of Tuesday 9 March

These expectations couldn't be met:
  Enough of The Long Letter in every shop, for Friday 19 March: waiting (through order BK-017-3)

These couldn't be made again:
  Enough on the shelves (through Books bought from the wholesaler)

One other open expectation doesn't rest on it.
```

## Every decision, on record

```bash
./demo decisions --short
```

```text
Decisions
  2026-12-21 14:57  you  order shelves-stocked@1.0, on 2027-02-05
  2026-12-21 14:57  you  buy-elsewhere shelves-stocked@1.0, on 2027-02-07
  2026-12-21 14:57  you  order shelves-stocked@1.0, on 2027-02-18
  2026-12-21 14:57  you  cancel shelves-stocked@1.0, on 2027-02-21
  2026-12-21 14:57  you  share to-the-popularity-site, on 2027-03-09
  2026-12-21 14:57  you  order shelves-stocked@1.0, on 2027-02-28
```

`./demo decisions` shows each in full, with the evidence it rested on.

## Things to try

- `./demo expectations 2027-02-09` looks back at how things stood on any morning.
- `./demo without quillmark` and `./demo touches the long letter` ask the same questions of something else.
- Start again and approve nothing on Monday 8 February: the expectation isn't met by the end of Friday, and it says why.
- `./demo book-list` shows the books on sale, what has been withdrawn, and which list that rests on.

## When you're done

```bash
./demo down
```

```text
Stopped, and the run's records removed.
```
