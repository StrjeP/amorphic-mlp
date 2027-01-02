# Capacity demo: making room

Shows how a system can predict that it will run out of disk three weeks ahead, and fix it before anything fails. Leads to a program that needed 125 MB of memory being replaced by one that uses 4.

The example is a disk that a nightly sales report depends on. The usual answer is an alarm when it is nearly full, and then a bigger disk. You want to hear sooner, lose nothing that somebody needs, and buy only as a last resort.

The shops and prices are invented. The files are real, on a disk kept small on purpose.

**If you start here:** the system proposes each change, shows its evidence, and waits for a person. [The pricing demo](../pricing/README.md#1-moving-the-work) shows this in its simplest form.

The three stories cover one year. They are best read in order, but each tour runs by itself.

## 1. Full by Christmas

*A shortage is easier to fix three weeks early.*

Every night the shops' orders arrive, and every morning there is a sales report. Each night also leaves a little more on the disk. The report has never been late, so nobody is looking.

On 3 December the system says that the disk will be full on Christmas Eve, and that there will be no report the next morning. Each kind of data has an owner, who has written down how long it must be kept. So the system proposes deleting old copies that nobody needs any longer. It leaves alone the one night that you are still using.

```bash
./capacity-demo tour
```

You need Java 21, curl and jq. The tour takes about two minutes, and a minute or two more the first time, while it builds. When you have finished, `./capacity-demo down` clears up.

## 2. Ask before you buy

*The dearest answer comes last, after everything the data allows.*

Twelve more shops open, and three times as many orders arrive each night. Orders must be kept for seven years, but after 90 days they needn't be quick to read. So the older ones move to cheaper storage.

Then nothing is left to delete or move, except one old folder that nobody has ever described. The system doesn't guess, and doesn't buy yet. It asks you, and your answer decides whether it has to buy anything.

```bash
./capacity-demo tour ask
```

## 3. A leaner program

*A shortage of memory is sometimes a program doing its work the hard way.*

A program needs a little more memory every night. Memory can't be added while it runs, so it has to be replaced before it fails.

Another version should make the same report with far less. That is only a claim, so the two run side by side for a week. All seven reports match, and the new one takes over. It uses 4 MB where the old one needed 125, and costs nothing more.

```bash
./capacity-demo tour memory
```

Stories 2 and 3 take about two minutes each.

## How the year ends

The sales report arrives 365 times out of 365, and you are asked four times about the disk. It holds 50 MB at most. Keeping everything on it would have taken 360.5 MB. What made the difference was the data's owners saying what they need.

`./capacity-demo decisions` shows everything you approved, and what came of it. Look before you run `down`, which clears it.

## Go further

- [The stories in full](docs/stories.md)
- [The deep dive](docs/deep-dive.md): why each step works
- **The larger ideas:** [the article](docs/article.md)
- **Do each step yourself:** [the guide](docs/guide.md), about 20 minutes for the first two stories
- [The details](docs/details.md): every command and file
- [The next demo](../forced-change/README.md): a change is forced on you, with a date
