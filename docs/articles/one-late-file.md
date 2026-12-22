# One Late File: Act 3 of the Data Pipeline Demo

**TL;DR**

- **Pipelines rest on each other.** A nightly report rests on every shop's file, a monthly report rests on every night, and the VAT rests on the month. Each is a pipeline of its own, with its own expectation.
- **To the next pipeline, a pipeline is an outsider.** Something is expected of it, and it says early when that is in danger, as the wholesaler did in act 2.
- **Each says only what it rests on,** and how long it needs once that is there. Nobody holds the whole network: it is worked out from those each time it is asked.
- **The same lateness means different things.** One shop's late file put the popularity report in danger and left the VAT on track, since the VAT had three weeks to spare.
- **A word can lift it.** When the shop said when the file would come, and that was soon enough, the danger was over a day before the file arrived.
- **What to do about it belongs to the specification.** The daily report holds a short night. Here the others only show that they are at risk.

In [act 1](reshaping-the-pipeline.md) we reshaped one pipeline. In [act 2](work-you-dont-run.md) we followed expectations that rest on people outside. By the end of act 2 several pipelines had come to rest on the nightly report, and act 3 asks what happens to all of them when one shop's file does not come.

To see it, run `./pipeline-demo tour network` from the top of the repository (Java 21, curl, jq and python3). It takes about four minutes. The [step-by-step guide](../network-guide.md) walks the same story by hand, with every output captured from a fresh clone. The shops are invented, and the days are simulated.

## A file that nobody missed

Before building anything, we tried it: took Leeds' file for the last night of February away, and ran the month.

Nothing noticed. Intake landed whatever files there were, and its checks said only that every row it read was whole. Every expectation said met. The popularity report told the site 46,153 copies, where the right number was 46,511, and the accountant was sent February's totals worked from the same short night.

So the first change was small. Each shop now owes a file every night, as an expectation like any other, and a night short of one is held. It is late, and never wrong, which is what act 1 told the board to expect.

## What rests on what

Each pipeline says what it rests on in its catalogue entry: which outcome, for which of its cycles (the same night, or every night of the month), and how long it needs once that is there. The popularity report needs six hours, so that a person can look. The VAT needs about a week with the accountant.

From that, each works back the latest that will do: its own deadline, less the time it needs. The network is never stored. It is worked out from what each says whenever somebody asks, so no pipeline needs to know about any but those it rests on.

## Monday: one file, two answers

On Monday 1 March, Leeds' file for Sunday has not come. The night is held, so the daily report and the sales by book are late. The question is what that means for the two that rest on every night of the month.

![On Monday the lateness reaches the popular books and stops short of the VAT](images/network/monday.svg)

What travels along the arrows is a delay: what is late, where it started, the last word on it, and until when. With no word from Leeds, "until when" is the day we would give up on the file, Thursday morning. The popularity report can wait until Wednesday noon, so it is in danger, and says so, naming the cause. The VAT can wait until 24 March, so it absorbs it and goes no further.

A dashboard that turns everything red after one failure is no help, and neither is one that stays green until each thing fails in turn. Here each heard on the first morning that anything could be known, and worked out for itself what it meant.

## Tuesday: their word

On Tuesday Leeds says the file will come by Wednesday morning. That is soon enough for the popularity report, so its danger is lifted a day before the file is here.

![On Tuesday, Leeds' word is soon enough, and the popular books are back on track](images/network/tuesday.svg)

A word is only a word. It is kept as the last thing we were told, and it is good until its time is past: if Wednesday morning went by with nothing, the danger would come back. It moves no deadline of ours. York, in the guide's last step, says Thursday, so there the danger stays and the popularity report goes a day late.

On Wednesday the file comes. It is checked, the night is run, the sales by book are added, and the month's popular books and the totals for the accountant go the same morning, whole. The danger clears along the way it came. The daily report stays not met, because it was late.

## Showing the risk, and leaving the action to the specification

Nothing in this act decides what to do about a late file. The daily report's own specification says to hold a short night. Another outcome could say to send its result marked as short, or to hand it to a person, and the specification is where that belongs. The signal carries no actions of its own: it says what happened, and each pipeline's expectation says what it means.

## Nobody chased for what we asked late

Drawing York's story morning by morning showed something the tables had hidden. The accountant should tell us by 3 March that it has our totals, but in York's story we only sent them on the 4th, so on that morning the VAT turned red for chasing the accountant over something it had just been given.

An expectation's milestone may now say how long somebody is given to answer from being asked, however late that was. The accountant has two and a half days, the same as it had when we were on time. It is a small rule, and it is the kind that a picture finds and a test does not, since every test had sent the totals on time.

## What carries over, and what is new

| | Act 2 | Act 3 |
|---|---|---|
| Who is late | Somebody outside | One of our own pipelines, or a shop |
| What we hear | Their word, and our own count | The same, passed along to whatever rests on it |
| In danger | When their date is after ours | When what it rests on may come after the latest that will do |
| What is stored | Events, and what we noticed | The same: in danger and cleared, once each, with the cause |

Everything else is worked out from those events each time, so any earlier morning can be asked about.

## What it does not show yet

- **The pipelines run in one app.** They speak only through these signals, so running them apart later should change no idea, though we have not tried it.
- **Hold is the only action.** Sending something marked as short, or to a person, is left to a later act.
- **Choosing between two expectations,** when only one can be met, is a different problem.
- **Nothing asks the other way.** The dates worked out here would let the popularity report ask Leeds to hurry, and nothing does so yet.
- **A night held in the middle of a month** and delivered after a later one is what the live name shows until the next night runs.

## Where it leads

Most monitoring watches steps. A step that has not run yet has nothing to report, and a pipeline that rests on it has no way to know. Following expectations, each with what it rests on and how long it needs, lets trouble reach the pipelines it touches on the morning it is first known, and lets each of them say whether it matters.

The plan is [docs/history/pipeline-network-plan.md](../history/pipeline-network-plan.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the first draft of this article. I find it a welcome way to accelerate things.
