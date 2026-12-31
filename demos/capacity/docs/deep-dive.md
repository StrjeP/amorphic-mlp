# Deep dive: why each step works

[The demo's page](../README.md) tells the three stories in short, and [the stories in full](stories.md) has every step. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

The larger ideas are in [the article](article.md).

## Seeing it three weeks ahead

The part of the system that watches and proposes is called the **governor**. Each night it measures how much of the disk is used. It draws a straight line through the last 14 nights, and follows the line to the night when the disk is full. You could check it with a ruler.

It speaks up when that night is within 21 nights. Both numbers were chosen for this demo, and are kept in [a file of rules](../run/governor-rules.yaml).

An alarm set at 90% would have gone off after the night of 14 December, ten nights before the disk filled. It would have said how full the disk was. The governor had twice as long, and said which report wouldn't arrive.

It is easy to check that the warning was right: start again, and approve nothing. The report arrives 84 times, and then on Christmas Eve the night's files don't fit, and there is no report.

A straight line has its limits. A sudden change, such as more shops opening, is only seen once some nights have been measured.

## What the data says it needs

Everything the system runs is listed in its **catalogue**, and here the data is listed too. For each kind of data, its owner has written down what it needs. That is its **specification**:

| Data | What it needs | Owner |
|---|---|---|
| Working copies | keep for a week. They can be made again from the orders | the reporting team |
| Orders | keep for seven years, and quick to read for 90 days | the intake team |
| Sales reports | keep always | the reporting team |
| An old folder, `exports-old` | nobody has said | nobody |

The owner writes what the data needs, and not what to do about it. "Keep for a week" stays true for years. Whether to delete anything depends on how much room there is today, so the governor works that out.

The old folder is left alone. Nobody has said that it can go, and the governor doesn't guess.

## Before anything is deleted

In the other demos, a change usually has a way back. A deletion has none, so it isn't enough that the owner allows it. The governor also looks for anything still using the data:

- a report that may read it
- a person who has **reserved** it, as you did with 10 November
- other data that would have to be made again from it

The governor can only find uses that it has been told about. So each report declares what it reads, and data that no report says it reads is never proposed for deletion. A use that nobody declared is still the likeliest way to lose something.

The working copies can be made again from the orders. That is why the orders matter more, and why they are kept.

## Saying yes from now on

Old copies pass their week every night. If you had to approve each deletion, it would soon become a habit, and you would stop looking.

So you can say yes to one kind of change, on one kind of data, from then on. This is an approval **in advance**, and it changes only who is asked. The same checks are made every time, and the same records are kept.

You can take it back at any time. It also lapses by itself if the data's owner changes, or what they say it needs, because that is no longer what you said yes to.

It is used only when room is needed. On Christmas Day the night you had reserved is still there, though you let it go weeks before.

## After a deletion

The proposal said that it would make 17.5 MB of room, and it did. Both figures are recorded, so a difference between them would show.

Ask for a night that was deleted, and you aren't just told that it is missing:

```text
The working copies for Thu 01 Oct 2026
It isn't here any more.
Deleted after the night of Thu 03 Dec 2026, approved by you as reporting.
It was 3 files, 313 KB.
It can be made again from the orders of the same night, which are still here.
```

## Moving what needn't be quick

What the owner says a kind of data needs, and how much room there is, decide what the governor does:

| What the owner has said | When room is short |
|---|---|
| It needn't be kept any longer | delete it, once nothing uses it |
| Keep it, but it needn't be quick | move it to cheaper storage |
| Keep it, and keep it quick | it stays, and more storage may be needed |
| Nothing | ask |

Orders must be kept for seven years, but need only be quick to read for 90 days. So the older ones can go where storage is cheaper, and each file takes 0.2 seconds longer to come.

**Whoever asks for them needn't know.** Data is asked for by a fixed name, its **address**, and never by the folder it is in. The address stays the same, and the place behind it changes.

**Nothing is lost on the way.** Each file is copied, and the copy is checked. Then its name is pointed at the copy, and only after that is the original removed. Nobody wrote that order down. Each of the four steps says what must be true before it runs, and the **planner**, the part of the system that works out how to get something done, finds the order from that.

**It can be undone,** so the owner needn't be asked. Whoever is in charge approves it, and that is you.

Cheaper isn't free, and the cost grows as orders pile up there. The first move costs 5 pence a month. By the end of the year there are 59.3 MB of orders on the cheaper storage, for about 59 pence a month. The same room on the disk would cost ten times as much. All the prices are invented.

## Asking before buying

In March the governor looks a year ahead, and counts on everything that the owners allow to be deleted or moved. Even so, less than a tenth of the disk would be free by 8 April. A tenth is what it tries to keep free, since a forecast can be a little wrong.

Only one thing is left that might make room: the folder that nobody has described. So the governor asks about that before it proposes buying anything. The answer might mean that nothing need be bought.

Neither answer is wrong. It depends on how finance use the files:

| Must they be quick to read? | What happens | What it costs |
|---|---|---|
| Yes | They stay, and the disk grows from 40 to 50 MB | £1 more a month |
| No | They move to the cheaper storage | 5 pence more a month |

Your answer goes into the catalogue, with who gave it, so nobody is asked again.

## Buying only what is needed

To keep a tenth free for the next year, the disk would have to hold 44 MB. Storage is sold 10 MB at a time, so the governor proposes 10. The proposal also says what was done first: 79.3 MB deleted, and 8.0 MB moved.

You can say yes from now on to a deletion or a move, but not to buying. Each purchase is put to you.

By the end of the year you have been asked four times, counting the first story. Another 475 changes were made without asking, because you had said yes to their kind.

## Seeing a shortage of memory

Memory is measured each night like the disk, and the governor draws the same kind of line. But it names a different night. For the disk, it names the night when the disk is full. For memory, it names the night when less than a tenth is free, and says that the program will fail soon after that.

Nobody can say which night to the day, because Java can't use the very last of its memory. The warning named 29 March. Left alone, the program ran out on 12 April, two weeks later, and has made no report since.

The figures are measured from a real program, so yours may differ by up to 1 MB or so, and the warning may come a night later.

## Proving the leaner program

The first program holds all 90 days of orders at once, so more orders need more memory. The leaner one reads one order at a time and keeps a total for each customer. More orders take it longer, but they don't need more room.

It could still be wrong. So it goes on **trial**: it makes the report each night too, and the two are compared. The report that people get still comes from the program in use. If one night had been different, the governor would have stopped the trial.

**Waiting would lose the proof.** Once the first program has failed, it makes no report, so there is nothing to compare with. The governor would then propose switching at once, and would say that no nights had been compared.

## The other way out

You could turn the leaner program down. The governor would then offer the one in use, with more memory:

| | Leaner program | Bigger program |
|---|---|---|
| How it works | One order at a time | All 90 days at once, as now |
| Memory it may use | 160 MB, as now | 200 MB |
| Memory it held on 31 May | 4.2 MB | 178.0 MB |
| Extra cost | nothing | £2 a month |

The bigger one has the same seven-night trial, though it is the same program. It goes on growing until all 90 days are busy ones, and then it stops. The governor worked that out in March, and 200 MB was enough.

Either way, every report arrives. The leaner one is offered first because it costs less. [The guide](guide.md) shows how to choose the other.

The leaner program still has its 160 MB. Giving back what it doesn't need is something the demo doesn't do yet.

## Where next

- [The article](article.md): the larger ideas, and what the demo doesn't show yet
- [The guide](guide.md): do each step yourself
- [The details](details.md): every command and file
