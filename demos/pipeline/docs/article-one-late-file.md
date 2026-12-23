# One Late File: The Data Pipeline Demo's Third Story

One shop did not send its file last night. Who needs to know, and who can carry on with their day?

The answer is rarely "everyone" and rarely "nobody". A sales report cannot be made without that file. A monthly list due on Wednesday might not be done in time. The VAT, due in four weeks, will not notice. This story is about each of them finding that out for itself, on the first morning that anybody could know.

In the first story, [Reshaping the pipeline](article.md), we reshaped one nightly job. In the second, [Work you don't run](article-work-you-dont-run.md), we followed work done by people outside. By the end of that, several jobs of our own had come to depend on the nightly report, and each of them has its own **expectation**: what must be done, and by when.

What you will see:

- **Our own jobs depend on each other,** in the same way that they depend on people outside. Something is expected of each one, and it says early when that is in danger, as the wholesaler did in the second story.
- **Each says only what it rests on,** which means what it waits for, and how long it needs once that is there. Nobody draws the whole network. It is worked out from those each time somebody asks.
- **The same lateness means different things.** One shop's late file put the list of popular books in danger and left the VAT on track, because the VAT had three weeks to spare.
- **An answer can be enough.** When the shop said when the file would come, and that was soon enough, the danger was over a day before the file arrived.
- **The system shows the risk, and does not decide what to do about it.** The nightly report waits for a missing file because its own expectation says so. The others only say that they are at risk.

To see it, run `./pipeline-demo tour network` from the top of the repository. It takes about four minutes, and needs Java 21, curl, jq and python3. The [step-by-step guide](guide-one-late-file.md) goes through the same story by hand. The shops are made up, the days are simulated, and the late file was planted.

## A file that nobody missed

Before building anything, we tried it: took Leeds' file for the last night of February away, and ran the month.

Nothing noticed. The first step collected whatever files there were, and its checks said only that every row it read was whole. Every expectation said met. The list of popular books, which goes to a site that ranks them, told the site 46,153 copies, where the right number was 46,511, and the accountant was sent February's totals worked from the same short night.

So the first change was small. Each shop now owes a file every night, as an expectation like any other, and a night short of one is held. It is late, and never wrong, which is what the board was told to expect in the first story.

## What rests on what

Each job says three things about itself: what it rests on, whether it needs that for one night or for every night of the month, and how long it needs once that is there. The list of popular books needs six hours, so that a person can look. The VAT needs about a week with the accountant.

From that, each works back the latest that will do: its own deadline, less the time it needs. The popular books are due on Wednesday at six in the evening, so everything they rest on must be there by noon. The network is never stored. It is worked out from what each says whenever somebody asks, so no job needs to know about any but those it rests on.

## Monday: one file, two answers

On Monday 1 March, Leeds' file for Sunday has not come. The night is held, so the nightly report and the sales of each book are late. The question is what that means for the two that rest on every night of the month.

![On Monday the lateness reaches the popular books and stops short of the VAT](images/one-late-file/monday.svg)

What travels along the arrows is the delay: what is late, where it started, the last thing we were told, and until when. A solid red arrow carries the lateness on. A dashed one, ended by a bar, stops it, because the next job has time to wait. With no word from Leeds, "until when" is the day we would give up on the file, Thursday morning. The popular books can wait only until noon on Wednesday, so they are in danger, and the system says so, with the reason. The VAT can wait until 24 March, so the trouble stops there.

A system that raises the alarm about everything after one failure is no help, and neither is one that says nothing until each job fails in turn. Here each job heard on the first morning that anything could be known, and worked out for itself what it meant.

## Tuesday: Leeds answers

On Tuesday Leeds says the file will come by Wednesday morning. That is soon enough for the popular books, so they are out of danger a day before the file is here.

![On Tuesday, Leeds' word is soon enough, and the popular books are back on track](images/one-late-file/tuesday.svg)

What Leeds says is only what Leeds says. It is kept as the last thing we were told, and it counts until its time is past: if Wednesday morning went by with no file, the danger would come back. It moves no deadline of ours. In the guide's last step it is York's file that is late, and York says Thursday. There the danger stays, and the popular books go a day late.

On Wednesday the file comes. It is checked, the night's report is made, and the sales of each book are added up. The month's popular books and the totals for the accountant go the same morning, with no night missing. The nightly report was late, and its expectation goes on saying that it was not met.

## Showing the risk, and leaving the action to somebody else

What travels from job to job carries no instructions. It says only what is late, and each job's expectation says what that means. The nightly report's expectation says to wait when a file is missing. Another could say to send the result marked as incomplete, or to hand it to a person, and the expectation is the place to say so.

## Nobody blamed for what we asked late

Drawing York's story morning by morning showed something the tables had hidden. The accountant should tell us by 3 March that our totals have arrived, but in York's story we only sent them on the 4th. So on that morning the VAT turned red, and the accountant was chased for an answer about something they had only just been given.

An expectation may now also say how long somebody has to answer once they are asked, however late that was. The accountant has two and a half days, the same as when we are on time. It is a small rule, and it is the kind that a picture finds and a test does not, since every test had sent the totals on time.

## What carries over, and what is new

| | Work you don't run | One late file |
|---|---|---|
| Who is late | Somebody outside | One of our own jobs, or a shop |
| What we hear | Their word, and our own count | The same, passed along to whatever rests on it |
| In danger | When their date is after ours | When what it rests on may come after the latest that will do |
| What is recorded | What happened, and what we noticed | The same, with when a job came to be in danger, when that was over, and why |

Everything else is worked out from the record each time, so you can ask about any earlier morning.

## What it does not show yet

- **All the jobs run in one app.** They tell each other nothing but what is late and until when, so it should work the same if they ran apart, though we have not tried it.
- **Waiting is the only thing it can do.** Sending something marked as incomplete, or handing it to a person, is not built.
- **Choosing between two expectations,** when only one can be met, is a different problem.
- **Nothing asks the other way.** The system knows that the popular books need Leeds' file by noon on Wednesday, and it could tell Leeds so. It does not yet.
- **A report made late can hide a newer one.** If a night in the middle of the month is held, and its report comes after the next night's, the board sees the older one until another night has run.

## Where it leads

Most monitoring watches steps. A step that has not run yet has nothing to report, and a job that rests on it has no way to know. Here each job says what it expects, what it rests on and how long it needs. That is enough for trouble to reach the jobs it touches on the first morning it is known, and for each of them to say whether it matters.

This is the last story about these shops. The next demo is [Judging the answer](../../agent/docs/article.md), where the steps are done by an AI. How this one was built is in its [plan](../../../docs/history/pipeline-network-plan.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the first draft of this article. I find it a welcome way to accelerate things.
