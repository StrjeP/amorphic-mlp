# Making Room: What the Capacity Demo Shows

![Five demos, each building on the others](../../../docs/articles/images/series/series-making-room.svg)

A report arrives every morning, and nobody has any complaints. The disk it runs on is slowly filling, and on Christmas Eve there will be no room left for the night's work. Who notices, and what do they do about it?

The usual answer is an alarm at 90% and a bigger disk. The alarm says nothing about what will be hurt or when, and the bigger disk is bought without anyone asking whether the data on it is still needed. This demo takes another route. The system forecasts the shortage, and the data itself says what may happen to it.

What you will see:

- **A shortage seen coming.** The system names the night the disk will be full, three weeks ahead, and the report that will not arrive.
- **Data that says what it needs.** For each kind, its owner has written down how long it is kept, how long it must be quick to read, and whether it can be made again.
- **The cheapest option first.** Delete what need not be kept, move what need not be quick, ask about what nobody has described, and buy storage last.
- **Care over the one change that cannot be undone.** Nothing is deleted while anything is known to use it, and each deletion leaves a record behind.
- **Saying yes once.** You can approve one kind of change from then on, and the same checks are still made every time.
- **A program replaced before it fails.** When a program runs short of memory, a leaner one runs beside it, and takes over once its reports have matched.

By the end of the year the report has arrived 365 times out of 365, and you have been asked four times. The disk holds 50 MB, where keeping everything would have taken 360.5 MB.

To watch it happen, run `./capacity-demo tour` from the top of the repository, then `./capacity-demo tour ask` and `./capacity-demo tour memory`. Each takes about two minutes, and they need Java 21, curl and jq. The shops, the prices and the dates are made up, and a year of nights runs in about a minute. The files are real, and so are the limits: a write that does not fit on the disk fails, and a program that needs too much memory is stopped.

In the first three demos a change starts because something new arrives, such as a Java version of a Python service, a cheaper pipeline or a better prompt, and it has to earn its place. Here it starts with a system that works, and is slowly running out of room.

## You have just taken charge

Every night the shops send their orders, working copies are made from them, and by 07:00 there is a sales report. It has arrived every morning since the first of October. (A working copy is a file made on the way to the report, such as the orders with the duplicates taken out.) The disk holds 40 MB, small on purpose, and nobody is looking at it.

You want three things: the report never misses its morning, nothing is lost that somebody needed, and you pay for no more than is necessary.

## Seen three weeks ahead

On 3 December the disk holds 31.4 MB, and every report has arrived on time. Any alarm set at 90% would still be silent.

One part of the system, called the **governor**, watches the measurements and proposes what to do. It draws a straight line through the last 14 nights, which anyone can check with a ruler, and carries it forward. The disk will be full on the night of 24 December, and there will be no sales report on Christmas morning.

It is easy to test whether the warning was right, by starting again and approving nothing. The report arrives after 84 nights, and fails on the 85th, which is 24 December.

## The data says what may happen to it

The system keeps a catalogue, a list of everything it runs and what each thing needs. In this demo the catalogue describes the data as well, and each kind has an owner, the team that looks after it:

| Data | What it needs | Owner |
|---|---|---|
| **orders** | keep for 7 years, quick to read for 90 days | the intake team |
| **working copies** | keep for 7 days; can be made again from the orders | the reporting team |
| **sales reports** | keep always | the reporting team |
| **exports-old** | nobody has said | nobody |

These are needs, and they leave out what to do about them. "Quick to read for 90 days" can stay true for years, whereas "move it to cheap storage" depends on what storage there is and what it costs today. The governor works out the action from the need:

| What the owner has said | When space runs short |
|---|---|
| It need not be kept any longer | delete it, once nothing uses it |
| Keep it, but it need not be quick | move it to cheaper storage |
| Keep it, and keep it quick | it stays, and more storage may be needed |
| Nothing | ask |

## Delete what nobody needs

Most of the disk is working copies, and most of those are older than the 7 days they are needed for. The governor proposes deleting them, and the proposal goes to the reporting team, who own the data.

Changes in these demos are built to have a way back where they can, and a deletion has none, so it has rules of its own. It is not enough that the owner allows it. The governor also looks for anything that still uses the data: a report that may read it, a person who has reserved it, or other data that would have to be made again from it. In the guide you are still checking the night of 10 November by hand, so you reserve it, and it is left out.

The governor can only find the uses it has been told about. Each report therefore declares the data it reads, and a kind of data that no report says it reads is never proposed for deletion. An undeclared use is the likeliest way to lose something.

You approve, and 17.5 MB is freed, as the proposal promised. Asking for a deleted night afterwards still gets a proper answer: when it was deleted, who approved it, and what it can be made from.

## Approve once, with the same checks every time

More working copies pass their 7 days every night, and approving each deletion by hand would soon become a habit. When you approve one, you can also say yes to that kind of change, on that kind of data, from then on.

That changes who is asked, and nothing else. The same checks are made every time and the same records are kept. It lapses if the data's owner changes, or what they say it needs, because that is no longer what you said yes to, and it can be taken back at any time.

When I worked in manufacturing, a machinist whose parts passed inspection again and again earned self-certification, and could still ask for an inspection at any time. This is a small step in the same direction.

## Move what need not be quick

In January twelve more shops open, and three times as many orders arrive each night. Within three weeks the governor speaks up again. The orders must be kept for seven years, so they cannot be deleted, but after 90 days they need not be quick to read. It proposes moving the oldest 46 nights to slower storage, for 5 pence more a month.

Data is asked for by a fixed name, its address, and never by the folder it is in, so whoever asks for an old night still gets it by the same name, with the same contents, only more slowly. This is [the first demo's idea](../../pricing/docs/deep-dive.md#how-the-app-stays-the-same) applied to data: the address stays the same while the place behind it changes.

A move takes four steps: copy the file, check the copy, point the name at it, and remove the original. Nobody wrote that order down. Each step says in the catalogue what must be true before it runs, and the **planner**, the part of the system that works out how to get something done, finds the order from that.

## Ask, when nobody has said

In March the governor warns again, and this time it has already counted everything the owners allow to be deleted or moved. One folder, `exports-old`, has been left alone all year, because nobody has ever described it.

Most systems have a folder like this one. Guessing is tempting and dangerous, so the governor asks, and it asks before it proposes buying anything. You find out that the files belong to finance, who need them for a year and open them every month. The answer goes into the catalogue, along with who gave it, and nobody is asked again.

## Buy last

Only now is there something to buy. The governor proposes 10 MB more, which keeps a tenth of the disk free for the next year, and says what was done first: 79.3 MB deleted and 8.0 MB moved.

The answer about the old exports decides this. Had finance said that they need not be quick to read, they would have moved to slower storage as well, and nothing would be bought. The tour lets you choose, and follows your answer.

## How the year ends

This is the year as the guide walks it, with the old exports kept quick to read:

| | |
|---|---|
| Reports delivered | 365 of 365 |
| Times you were asked | 4: one deletion, one move, one question, one purchase |
| The disk | 50 MB, with 38.4 MB used |
| Keeping everything would have taken | 360.5 MB |

## A second shortage: memory

The memory tour is a run of its own, through the same year. In February marketing asks for one more report each morning: what each customer has spent over the last 90 days. A separate program makes it, and may use 160 MB of memory. It reads all 90 days at once, and as each small old day drops out, a day three times the size comes in. On its first night it holds 87.9 MB, and by 8 March it holds 116.4 MB.

The governor has seen this kind of line before. After 8 March it says that less than a tenth of the memory will be free on 29 March, and that soon after that the program will run out. Left alone, the program fails on 12 April.

A disk can be made bigger where it stands. Memory cannot be added to a program that is already running, so the program has to be replaced, and that brings back the approach of [the first demo](../../pricing/README.md#1-moving-the-work). The cheapest way out goes first again. The catalogue holds another version of the program, which reads one order at a time and should make the same report with far less memory. That is only a claim, so it runs beside the one in use for seven nights, while marketing still gets the report it knows. All seven reports match, and the new program holds 4.2 MB at most against 125.0 MB. You approve, and it takes over. On 12 April the report arrives as usual.

Had you said no, the governor would have offered the same program with 200 MB, for £2 more a month, on the same seven-night trial. Both endings deliver every report. The shortage looked like a need for more memory, and the cheaper answer was a different shape.

## What carries over, and what is new

| | The demos before it | Making room |
|---|---|---|
| What starts a change | Something new or cheaper is available | A measurement, followed over time |
| What changes | Which code answers, and in what shape | What the system runs on, and where its data lives |
| What the evidence is | Two answers compared | A forecast, and then whether it came true |
| Going back | The earlier version or pipeline is kept until the new one is trusted | Data that was moved can be brought back, while there is room; a deletion cannot be undone |

The governor plays the same part: it proposes from the evidence, a person approves, and each decision is recorded with what it rested on.

## What it does not show yet

- The forecast is a straight line. Seasons and sudden jumps will catch it out, and it corrects itself only as new nights are measured.
- There is no backup. A deleted or moved file here has no other copy.
- Some data must be deleted after a certain time, whatever the space. That is a legal duty, and an owner has no way to say so yet.
- Nothing is given back. The leaner program keeps its limit of 160 MB, and storage that is no longer needed stays paid for.
- Once a new program has taken over, there is no move to go back to the old one.

## Where it leads

[The Governor](../../../docs/articles/the-governor.md) ends by looking ahead to capacity that rises before it is needed. This is a first, small version of that. It also suggests that capacity may not need to rise as often as we think. At the end of the year the disk held about a tenth of what keeping everything there would have taken, and what made the difference was the data's owners saying what they need.

To do each step yourself, follow [the guide](guide.md). [The demo in detail](details.md) has every command and file.

The next demo is [Patched by Friday](../../forced-change/docs/article.md), where the change is forced on you, with a date.

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the first draft of this article. I find it a welcome way to accelerate things.
