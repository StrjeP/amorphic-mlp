# One late file: a step-by-step guide

This guide takes you through the data pipeline demo's third story on your own machine, one step at a time. If you
haven't seen the demo yet, start with [its short page](../pipeline-demo-env/README.md), which takes under five minutes
to read.

You look after a job that runs every night for six shops, and several other jobs now depend on it. The night's sales
report needs a file from every shop. The sales of each book need the report. A site that ranks books wants the month's
most popular ones by the 3rd, and the accountant needs the month's totals in time to work out the VAT, the tax on what
was sold, by the 31st. For each job it is written down what must be done, and by when, which is called its
**expectation**.

Here one shop's file for the last night of February is late, and you see what that means for each of them. You will:

1. see which job waits on which;
2. hold a shop's file back, and see which jobs are in danger and which have time;
3. hear from the shop when it will come;
4. see the work go on when it does;
5. draw the whole thing, morning by morning;
6. try a shop whose answer is too late.

Allow about 20 minutes, or four for the [narrated tour](#the-short-version-a-narrated-tour). You don't need to have done
the first two stories. Every output below is real, captured from a fresh clone on 2026-12-22, and `...` marks lines left out. The
sample data is the same on every machine, so your figures will match.

**Days are simulated.** Each night's work runs at 02:00, and the post is opened at 06:00. The shops and everyone else outside
are made up, and played by a program of their own, which sees only what is posted to it.

For why it works this way, read [the article](articles/one-late-file.md), and for how it was built,
[the plan](history/pipeline-network-plan.md). To look something up, see
[the demo in detail](../pipeline-demo-env/DETAILS.md).

## Before you start

You need:

- **Java 21** on the PATH. The demo doesn't need Docker.
- **git**, **curl**, **jq** and **python3**.
- Free port **8200**. Set `APP_PORT` to use another.

```bash
git clone https://github.com/StrjeP/amorphic-mlp.git
```

```bash
cd amorphic-mlp/pipeline-demo-env
```

Every command here runs from that directory. The first one builds the app, which takes a minute or two.

**This starts from a fresh run.** If you have a run from another story, `./demo down` stops it and removes what it wrote.

## The short version: a narrated tour

```bash
./demo tour network
```

The tour tells the same story in plain words, and stops between its parts (`--no-pause` runs straight through). There is
nothing to approve: you only watch. It ends:

```text
What just happened
      What happened                                What it meant
  1   five jobs, each waiting on another           each says only what it waits for
  2   Leeds' file for Sunday, late                 popular books in danger; the VAT has time
  3   Leeds says Wednesday                         out of danger, on Leeds' word
  4   the file comes, and the work goes on         popular books sent in time, no night missing
  5   the whole story, morning by morning          drawn from what was recorded
```

Run `./demo down` before following the rest, so you start fresh.

## 1. What waits on what

Build and start the app and run the first night of February. Then start the sales of each book, and agree that the month's
popular books may go to the site. These come from the second story, and each command prints what it added:

```bash
./demo up
```

```bash
./demo night 2027-02-01
```

```bash
./demo books
```

```bash
./demo popularity agree
```

Now say that every shop owes a file every night. Until now nothing knew which files to expect, so a night with a shop
missing passed every check:

```bash
./demo shops
```

```text
Each shop now owes us a file every night
Until now nobody knew which files to expect: a night short of a shop passed every check. From the next night
on, each file is an expectation like any other, and a night with one missing is held: late, and never short.

Published:
  change 82: the outcome shops-files 1.0
  change 83: the outcome file-from-bristol 1.0
  change 84: the outcome file-from-cardiff 1.0
  change 85: the outcome file-from-glasgow 1.0
  change 86: the outcome file-from-leeds 1.0
  change 87: the outcome file-from-norwich 1.0
  change 88: the outcome file-from-york 1.0
  change 89: the outcome daily-sales-report 1.1, which rests on them all and is held while one is missing

Asked, each night: Bristol, Cardiff, Glasgow, Leeds, Norwich, York.
To see one go missing: ./demo night 2027-02-28 --without leeds
```

The `change` lines are additions to the catalogue, the system's list of everything it can do and what is expected of it.

Run the rest of February up to the Saturday. Each night prints a line. Now and then the governor, the part of the system
that proposes what to do next, proposes ordering more books. That belongs to the second story, so leave it:

```bash
./demo nights 2027-02-02 2027-02-27
```

Now ask what waits on what:

```bash
./demo network 2027-02-27
```

```text
What rests on what, on the morning of Saturday 27 February, for the night of Friday 26 February
                                 the expectation  no later than     needs it by       what it rests on
Every shop's file is in          met              Tue 2 Mar 06:00
  The daily sales report         met              Sat 27 Feb 07:00  Sat 27 Feb 06:00  here
    Sales by book, every night   met              Sat 27 Feb 07:00  Sat 27 Feb 06:30  here
      The VAT, worked out        on track         Wed 31 Mar 18:00  Wed 24 Mar 18:00  26 of 28 nights here
      The month's popular books  on track         Wed 3 Mar 18:00   Wed 3 Mar 12:00   26 of 28 nights here

The VAT, worked out can go on without “The book list is current”, with what the last lists say each thing is.
The month's popular books can go on without “The book list is current”, with the titles on the last lists that came.

Each is under what it rests on, and says only that: the network is worked out from those.
```

How to read it:

- Each line waits on the one it is set in under, which the demo calls **resting on** it. The last two both rest on the
  sales by book.
- **No later than** is when it must be done.
- **Needs it by** is the latest that what it waits for can arrive and still leave time to do the work.
- **What it rests on** says whether that is here yet.

Look at the last two. They wait for the same nights, but the VAT can wait three weeks longer.

Each job says only what it rests on and how long it needs. Nobody drew the whole network: the system works it out from
those whenever you ask.

## 2. Monday: one file is late

Run the last night of February with Leeds' file held back. Every file is really there, so this is how one goes missing:

```bash
./demo night 2027-02-28 --without leeds
```

```text
Night 2027-02-28: stopped, and no report was made. step 'intake': the night is held, since no file has come
  from Leeds
  Monday 1 March, 06:00: in the post, Tern and Thistle's list for Monday 1 March, Quillmark's list for Monday
    1 March; February's totals can't go to the accountant: the sales aren't added up for 2027-02-28; February's
    popular books can't go to Wellthumbed: the sales aren't added up for 2027-02-28; Leeds' file for Sunday 28
    February hasn't come, so Leeds has been chased; February's popular books: in danger, since all it rests on
    must be here by Wednesday 3 March 12:00, and may not be until Thursday 4 March 07:30, because Leeds' file for
    Sunday 28 February is late.
  The governor proposes order-BK-017-1: The Long Letter (BK-017) is running low in 6 shops. Buying 240 copies
    from the wholesaler puts enough of it in the shops by Friday 12 March. See ./demo propose.
```

That night's report isn't made yet. It will be late, but it won't go out with a shop missing. Leeds has been asked for the
file again. Now ask what it means for each job:

```bash
./demo network 2027-03-01
```

```text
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

With no word from Leeds, the system allows for the worst: the file might not come before Thursday, the day we would give
up on it. The popular books need it by noon on Wednesday, so they are in danger. The VAT can wait until 24 March, so it is
still on track. Neither is due yet, so there is time to do something.

`./demo progress` shows the same morning in another way. Each dot is a stage the work has reached, and the expectation is
on the right:

```bash
./demo progress
```

```text
How far each has got, on the morning of Monday 1 March
                           new  started  running  complete  success   the expectation
Made here, last night:
The daily sales report     ●────●────────●──────────────────✗     LATE
Sales by book              ●                                      LATE
Resting on other people, or on a day to come:
Every shop's file is in                                           LATE, due Sun 28 Feb
  Bristol's file           ●────●─────────────────●─────────●     met
  Cardiff's file           ●────●─────────────────●─────────●     met
  Glasgow's file           ●────●─────────────────●─────────●     met
  Leeds' file              ●────●                                 LATE
  Norwich's file           ●────●─────────────────●─────────●     met
  York's file              ●────●─────────────────●─────────●     met
The book list is current                                          met
  Tern and Thistle's list  ●────●─────────────────●─────────●     met
  Quillmark's list         ●────●─────────────────●─────────●     met
February's popular books   ●                                      IN DANGER, due Wed 3 Mar
February's VAT figures     ●                                      on track, due Wed 31 Mar

Left out: 4 that were over more than a week before.

● a state we saw   ─ one passed that nobody told us of   ✗ failed
Complete is their word, or the thing itself arriving. Success is our own check.
One of them, day by day: ./demo progress <name>
```

## 3. Tuesday: Leeds answers

Let the next morning come:

```bash
./demo mornings 2027-03-02
```

```text
The mornings up to Tuesday 2 March, with no night's files before them:
  Tuesday 2 March, 06:00: in the post, word from Leeds, that its file will come by Wednesday 3 March 06:00;
    February's popular books: out of danger, since Leeds says that its file will come by Wednesday 3 March 06:00.
```

Leeds says Wednesday morning, which is soon enough, so the popular books are out of danger a day before the file is here.
This is only Leeds' word. If Wednesday morning goes by with no file, the danger is back. `./demo network 2027-03-02` shows each line with
the new date.

## 4. Wednesday: it comes

```bash
./demo mornings 2027-03-04
```

```text
The mornings up to Thursday 4 March, with no night's files before them:
  Wednesday 3 March, 06:00: in the post, Leeds' file for Sunday 28 February; the night of Sunday 28 February
    was held, and has been run now that every shop's file is in.
  Thursday 4 March, 06:00: in the post, the accountant's word that February's totals are taken: they expect
    to be done on Tuesday 9 March.
```

The file is checked, Sunday's report is made, and the sales of each book are added up. The month's popular books and the
totals for the accountant go the same morning, with no night missing. Here is how the popular books went, day by day:

```bash
./demo progress popular books
```

```text
Day by day, each morning that something had changed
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

And here is everything, now that it is over:

```bash
./demo network 2027-03-04
```

```text
What rests on what, on the morning of Thursday 4 March, for the night of Sunday 28 February
                                 the expectation  no later than     needs it by       what it rests on
Every shop's file is in          met              Thu 4 Mar 06:00
  The daily sales report         not met          Mon 1 Mar 07:00   Mon 1 Mar 06:00   here
    Sales by book, every night   not met          Mon 1 Mar 07:00   Mon 1 Mar 06:30   here
      The VAT, worked out        on track         Wed 31 Mar 18:00  Wed 24 Mar 18:00  28 of 28 nights here
      The month's popular books  met              Wed 3 Mar 18:00   Wed 3 Mar 12:00   28 of 28 nights here
```

Sunday's report and the sales by book were late, and the record goes on saying so. The popular books waited for them and
still went out in time, and the VAT has weeks to spare.

## 5. The picture, morning by morning

```bash
./demo picture 2027-02-28 2027-03-04
```

It writes one page, `.run/network.html`, and opens it. There is a picture for each morning that something changed, with
what changed in words. A solid red arrow means one job's lateness makes the next one late, or puts it in danger. A dashed
arrow that ends in a bar means the next one has time to wait, so the trouble stops there. On the Monday it reaches the
popular books and stops short of the VAT. With no dates, `./demo picture` draws the latest trouble.

## 6. An answer that is too late

Start again, and hold York's file back instead. York will say Thursday:

```bash
./demo down
```

Then the commands of steps 1 and 2 with `--without york`, and:

```bash
./demo mornings 2027-03-02
```

```bash
./demo network 2027-03-02
```

```text
What rests on what, on the morning of Tuesday 2 March, for the night of Sunday 28 February
                                 the expectation  no later than     needs it by       what it rests on
Every shop's file is in          LATE             Thu 4 Mar 06:00
  The daily sales report         not met          Mon 1 Mar 07:00   Mon 1 Mar 06:00   late until Thu 4 Mar 06:00
    Sales by book, every night   not met          Mon 1 Mar 07:00   Mon 1 Mar 06:30   late until Thu 4 Mar 07:00
      The VAT, worked out        on track         Wed 31 Mar 18:00  Wed 24 Mar 18:00  27 of 28 nights here, 1 late until Thu 4 Mar 07:30
      The month's popular books  IN DANGER        Wed 3 Mar 18:00   Wed 3 Mar 12:00   27 of 28 nights here, 1 late until Thu 4 Mar 07:30

It starts here: York's file for Sunday 28 February is late. York says that its file will come by Thursday 4
  March 06:00.
  The VAT, worked out: can wait for it until Wed 24 Mar 18:00.
  The month's popular books: can't wait for it past Wed 3 Mar 12:00.
```

Thursday is too late for the popular books, so they are still in danger. When the file comes, the work goes on as before,
and the popular books go a day late:

```bash
./demo mornings 2027-03-04
```

```text
The mornings up to Thursday 4 March, with no night's files before them:
  Thursday 4 March, 06:00: in the post, York's file for Sunday 28 February; the night of Sunday 28 February
    was held, and has been run now that every shop's file is in; February's popular books, for Wednesday 3 March:
    not done, so we are late.
```

```bash
./demo progress popular books
```

```text
Day by day, each morning that something had changed
February's popular books, for Wednesday 3 March: expected of us
              new  started  running  complete  success   the expectation
  Mon 1 Mar   ●                                      IN DANGER
              all it rests on must be here by Wednesday 3 March 12:00, and may not be until
              Thursday 4 March 07:30, because York's file for Sunday 28 February is late
  Thu 4 Mar   ●──────────────────────●─────────●     not met
              sent to Wellthumbed
```

The system asked York for the file again and showed what was in danger, and did no more about it. That is on purpose. What
to do is for each job's expectation to say. The nightly report's says to wait for a missing file. Another could say to send the result marked as
incomplete, or to hand it to a person.

## Things to try

- `./demo network 2027-02-11` looks at any morning.
- `./demo night 2027-02-14 --without cardiff`, in a fresh run, holds a night in the middle of the month: the VAT and the
  popular books both have time for it.
- `./demo progress leeds` follows Leeds' file, morning by morning.

## When you're done

```bash
./demo down
```

```text
Stopped, and the run's records removed.
```

## Where next

- **The next demo:** [Judging the answer](agent-guide.md), where the steps are done by an AI.
- **Why it works this way:** [the article](articles/one-late-file.md).
