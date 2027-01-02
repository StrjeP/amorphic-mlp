# Pipeline demo: doing less work

Shows how a data pipeline can be optimised across the teams that share it. The system finds the checks that are repeated and the steps that can be merged, then proves that the report is unchanged. Leads to pipelines that depend on outside companies, and on each other.

The example is a nightly sales report, made from six shops' orders.

**If you start here:** a new way of doing a job first runs beside the old one. Their answers are compared, and a person approves it. [The pricing demo](../pricing/README.md#1-moving-the-work) shows this with a single job.

The stories are best read in order, but each tour runs by itself.

## 1. One check too many

Two teams turn the day's orders into a sales report for the board. **Intake** collects the orders, and checks that nothing is missing. **Reporting** checks that again, then adds up each shop's sales.

The system spots that the second check adds nothing, and plans the same report without it. Both ways run side by side for a week. The reports match, both teams agree, and the new way takes over.

```bash
./pipeline-demo tour simple
```

You need Java 21, curl, jq and python3. The tour takes about a minute, and a minute or two more the first time, while it builds. When you have finished, `./pipeline-demo down` clears up.

## 2. Four teams

*Waste builds up between teams, and work can be combined across them.*

The job has grown to four teams and nine steps. Each team is being careful, so together they read the night's orders eight times and copy them three times.

The system finds four checks that add nothing. Then it goes further, and joins three teams' work into one step. The orders are read twice and copied once. The old way is kept until every kind of night has gone well without it.

```bash
./pipeline-demo tour
```

## 3. A change on purpose

*A fix says beforehand what it will change, and is held to that.*

The shops start sending refunds in the same files as sales. Every check passes, but each refund is added when it should be taken off. The board is told that sales are about £6,000 a night higher than they are.

This time the new report mustn't match the old one. So the fix says what will differ, and a person checks the one figure it can't explain. Then the ten wrong nights are made again.

```bash
./pipeline-demo tour refunds
```

## 4. An order in danger

*You hear of trouble while there is time to act, and believe only what you have counted.*

The shops now sell books, and a wholesaler takes a week to deliver them. You can't look inside its work. All you see is what it tells you.

You order 240 copies for Friday. On Monday the wholesaler can send only 160 in time. You choose whether to wait or buy the rest elsewhere. When its box arrives there are 159, though it says 160.

```bash
./pipeline-demo tour order
```

This story and the next also need [uv](https://docs.astral.sh/uv/), which runs the program that plays the people outside.

## 5. Sent out, and checked on return

*You can check an expert's work without being the expert.*

An accountant works out the tax each shop owes. You couldn't work it out yourself, but you can check that they used the numbers you sent.

They didn't. They worked from the wholesaler's bill, which charged for the missing book. The figures go straight back, and return correct with weeks to spare.

```bash
./pipeline-demo tour accountant
```

## 6. One late file

*One late file means something different to each job that waits for it.*

One shop's file doesn't arrive. The nightly report has to wait. A monthly list might be late, and the tax has weeks to spare. Each job works that out for itself, and says so on the first morning.

```bash
./pipeline-demo tour network
```

Stories 2 to 6 take about two minutes each.

## Go further

- [The stories in full](docs/stories.md)
- [The deep dive](docs/deep-dive.md): why each step works
- **The larger ideas:** the articles on [reshaping the pipeline](docs/article.md) (stories 2 and 3), [work you don't run](docs/article-work-you-dont-run.md) (stories 4 and 5) and [one late file](docs/article-one-late-file.md)
- **Do each step yourself:** the guides to [reshaping the pipeline](docs/guide.md), [work you don't run](docs/guide-work-you-dont-run.md) and [one late file](docs/guide-one-late-file.md)
- [The details](docs/details.md): every command, setting and record
- [The next demo](../agent/README.md): the steps are done by an AI, and no two good answers are quite the same
