# Making room, in detail

**You don't need this page to follow the demo.** It is the reference: every command and file. New here? Read the
[short page](../README.md) and run the tour.

Every night the shops' orders arrive, and a sales report is made by morning. The disk is slowly filling. The governor
sees it three weeks before it hurts anyone, and makes room with the cheapest thing the data's owners allow: it deletes
what needn't be kept, moves what needn't be quick to read, asks about what nobody has described, and buys storage last.

Run these from the top of the repository. In each, Enter approves a proposal, and `--no-pause` runs straight through.
With `--no-pause` nobody is asked, so the record says that `the tour` approved it. The
first part of the story, up to Christmas, takes about two minutes:

```bash
./capacity-demo tour
```

The rest of the year takes about two more, and asks you one question:

```bash
./capacity-demo tour ask
```

The last story is about memory. A new report's program needs more each night, and its replacement has to prove itself
beside it before it takes over:

```bash
./capacity-demo tour memory
```

To do each step by hand, follow [the guide](guide.md). The plan, with its story and decisions, is
[docs/history/capacity-demo-plan.md](../../../docs/history/capacity-demo-plan.md).

It needs Java 21, curl and jq, and port 8400 (`APP_PORT` moves it). There is no Docker and no cloud account. The shops,
their orders and the prices are invented. The files are real, on a disk of 40 MB, small on purpose.

## Commands

`./capacity-demo help` lists them all.

| Command | What it does |
|---|---|
| `tour`, `tour ask`, `tour memory` | The tours: up to Christmas, the rest of the year, and the story about memory. Each starts from a fresh run |
| `run`, `until <night>` | Runs the next night, or every night up to one (2026-10-01 to 2027-09-30) |
| `disk`, `forecast`, `data` | How full the disk is, where it is heading, and what each kind of data needs |
| `approve <proposal> [--always]` | Approves what the governor proposes, once or from now on |
| `ask-again <kind>`, `undo <move>` | Takes back an approval given with `--always`, or brings back what moved |
| `answer <data>` | Says what data nobody has described is, and what it needs |
| `reserve`, `release`, `read` | Keeps one night from being deleted, lets it go, or shows what is there |
| `start customer-spend`, `memory` | Starts a second report, and shows the memory its program needs and the ways out |
| `decline <proposal>` | Turns down a change of that program, so the next way out is offered |
| `decisions` | What you were asked, and what came of it |
| `down` | Stops the app, and removes what it wrote |

## What is in `run/`

| Path | What it is |
|---|---|
| [catalogue.yaml](../run/catalogue.yaml), `schemas/` | The report's steps, what each kind of data needs, and the storage there is. Each run works on its own copy, which is where answers and purchases go, so a change here takes effect after `down` |
| [governor-rules.yaml](../run/governor-rules.yaml) | When the governor speaks up (21 nights ahead), how much it keeps free (a tenth), and how it forecasts |
| `demo` | The commands. `./capacity-demo` runs it from the top of the repository |
| `scripts/tour-christmas.sh`, `scripts/tour-ask.sh`, `scripts/tour-memory.sh` | The three tours; `tour-lib.sh` is what they share |
| [`../job/`](../job), beside `run/` | The second report's two programs, each run with a memory limit of its own |
