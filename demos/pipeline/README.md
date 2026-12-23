# Reshaping the pipeline: the data pipeline demo

## Start here: one check too many

Two teams turn the day's orders from six shops into a sales report. **Intake** collects the orders, and checks that nothing is missing. **Reporting** checks that again, then adds up each shop's sales.

The system spots that the second check adds nothing, and plans the same report without it. Both ways run side by side for a week. The reports match, both teams agree, and the new way takes over.

```bash
./pipeline-demo tour simple
```

It takes about a minute, and a minute or two more the first time, while it builds. You need Java 21, curl, jq and python3.

## The full pipeline: four teams

You have just taken charge of a job that runs every night. Four teams take the day's orders from six shops, one team after another, and turn them into a sales report for the board.

The report is right, but it is costly to make. Each team checks what it is handed, and keeps its own copy in case it has to start again. So the night's orders are read eight times and copied three times. Every team is being careful with the part it can see, and nobody can see the whole.

You want it cheaper. The board's report must never be wrong on the way, and every team whose work changes has to agree.

## Run it

You need Java 21, curl, jq and python3. From the top of the repository:

```bash
./pipeline-demo tour
```

It takes about five minutes, and a minute or two more the first time, while it builds. The nights are simulated, so weeks go by in moments. Nothing changes until you press Enter to approve it.

To stop it and clear up:

```bash
./pipeline-demo down
```

## What you will see

1. **The job as it is.** Nine steps, eight readings of the orders, three copies.
2. **Checks that add nothing.** The system finds four steps that check what an earlier team has already made sure of.
3. **A shorter way.** It works out a new set of steps that reads the orders twice and copies them once.
4. **A week of proof.** The new way runs beside the old one every night. The board still gets the old report, and the two must match.
5. **Every team agrees.** Then one more night has to go well before the board gets the new one.
6. **The old way is kept, just in case.** It stays ready until ordinary nights, Sundays, a month end and a quarter end have all gone well without it.
7. **The old way is switched off,** along with two copies that nothing uses any more.
8. **A change that is meant to give different figures.** Refunds were being counted as sales. The fix says exactly what should differ, and anything else that differs would stop it. Then the past reports are corrected.

## The moment that matters

This is step 2, from a real run:

```text
  Cleaning's cleaning-check ensures nothing new: intake.orders is already complete, made so by Intake's
    intake.
  ...

4 of 9 steps add nothing: each checks what an earlier team already made true.
```

Nobody had to go and ask the four teams. Each step says what it needs and what it guarantees, and the system reads those side by side. That is called the step's **contract**, and the part that works out the shorter way from the contracts is the **planner**.

![Four teams, nine steps and three copies: each team checks again what the one before it handed over](docs/images/as-it-is.svg)

In the picture, **dedupe** means taking out orders that were sent twice, and **join** means adding each customer's region.

## Who decides

You do, and so does each team whose work would change. The system proposes each move with the evidence for it. The part that does this is called the **governor**. It can't approve its own proposals, and every decision is recorded with who made it and why.

## Two more stories

The same shops, later on. Each starts afresh, so you can run them in any order.

**Work you don't run** (`./pipeline-demo tour partners`, about eight minutes; it also needs [uv](https://docs.astral.sh/uv/)). The shops now sell books, and you depend on suppliers, a wholesaler and an accountant. You can't see inside their work or run it again. So the system keeps track of what is expected, of whom and by when, hears of trouble while there is time to act, and checks what comes back before believing it.

**One late file** (`./pipeline-demo tour network`, about four minutes). One shop's file doesn't arrive, and several other jobs rest on it. Each works out what that means for itself. A list of popular books, due on Wednesday, is in danger. The VAT, due at the end of the month, has time to wait.

## Worth knowing

| Command | What it does |
|---|---|
| `./pipeline-demo tour simple` | One check too many, the place to start |
| `./pipeline-demo tour` | The full pipeline. Add `partners` or `network` for the later stories |
| `./pipeline-demo explain` | Which steps add nothing, and why. After the tour there are none left: run `down` first to see the four |
| `./pipeline-demo plan` | The shorter way, step by step, beside the one in use |
| `./pipeline-demo decisions --short` | Every decision so far |
| `./pipeline-demo help` | Every command |

Look at the decisions before you run `down`, which clears the records.

## Where next

| | Why it works this way | Do each step yourself |
|---|---|---|
| Reshaping the pipeline | [Article](docs/article.md) | [Guide](docs/guide.md), about 30 minutes |
| Work you don't run | [Article](docs/article-work-you-dont-run.md) | [Guide](docs/guide-work-you-dont-run.md), about 30 minutes |
| One late file | [Article](docs/article-one-late-file.md) | [Guide](docs/guide-one-late-file.md), about 20 minutes |

- **Every part of it, with real output:** [the demo in detail](docs/details.md)
- **The next demo:** [Judging the answer](../agent/docs/article.md), where the steps are done by an AI, and no two good answers are quite the same
