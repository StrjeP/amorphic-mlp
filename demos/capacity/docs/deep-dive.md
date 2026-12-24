# Deep dive: why each step works

[The demo's page](../README.md) tells the first story, "Full by Christmas", in short, and `./capacity-demo tour` shows it happening. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

The rest of the year, and the story about memory, are in [the article](article.md).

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

## Where next

- [The article](article.md): the larger ideas, the rest of the year, and what the demo doesn't show yet
- [The guide](guide.md): do each step yourself
- `./capacity-demo tour storage`: the whole year, in about five minutes
