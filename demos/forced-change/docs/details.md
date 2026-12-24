# Patched by Friday, in detail

**You don't need this page to follow the demo.** It is the reference: every command and file. New here? Read the
[short page](../README.md) and run the tour.

A library in a shop's six small services has a hole, and everything that contains it must be patched by Friday. An AI
writes the change once, as a short set of rules (a **rewrite**), and no AI is needed after that. The same rewrite on the
same code always gives the same result, so the change can be read, corrected once for every service, and checked long
afterwards. Each patched build still has to earn its place beside the old one.

Run these from the top of the repository. In each, Enter approves the rules and each patched service, and `--no-pause`
runs straight through. The first part of the story, up to Wednesday, takes about two minutes:

```bash
./forced-change-demo tour
```

Thursday, when a fault is caught, takes about two more, and asks you one question:

```bash
./forced-change-demo tour caught
```

Friday, and the service that can't be patched, takes about two again, and asks what you want to do:

```bash
./forced-change-demo tour friday
```

The whole week takes about seven, and asks you two questions:

```bash
./forced-change-demo tour week
```

To do each step by hand, follow [the guide](guide.md). For what it means, read
[the article](article.md). The plan, with its story and decisions, is
[docs/history/forced-change-demo-plan.md](../../../docs/history/forced-change-demo-plan.md).

It needs Java 21, curl and jq, and port 8500 (`APP_PORT` moves it). There is no Docker and no account with an AI
provider: the AI's work was recorded beforehand, and the demo never calls a model. The shop and the library are invented.

## Commands

`./forced-change-demo help` lists them all.

| Command | What it does |
|---|---|
| `tour`, `tour caught`, `tour friday` | The first three stories, each from a fresh run. `tour friday` takes `--labels` too |
| `tour week` | The whole week, from a fresh run. `--labels older`, `off` or `accept` answers its second question beforehand |
| `notice`, `plan`, `today` | Which builds contain the library, the steps to be rid of it, and where each service stands |
| `run [day]` | Sends a day's requests (2027-03-01 to 2027-03-05, then 2027-03-08 and 2027-03-15) |
| `rewrite write`, `prove`, `apply <service>` | Takes the AI's recorded rewrite, proves it, and patches a service with it |
| `rewrite approve` | You have read the rewrite and say it may be used. Your name is recorded (`DEMO_APPROVER`), and each version needs this |
| `rewrite show [service]` | The rewrite itself, or the lines it changed in a service |
| `replay <service>` | Sends the service's earlier requests to both builds, for faster evidence |
| `take-over <service>` | Has a patched build serve, if it has earned it |
| `rewrite withdraw <service>`, `rewrite again` | Withdraws a rewrite for what was caught, and runs the next version over every service |
| `case <service> ...` | Adds a recorded case that every later build must get right |
| `ways <service>`, `choose <service> ...` | The ways out for a service that can't be patched, and your choice |
| `hole [service]` | Tries the hole itself on copies of the builds: the old ones get stuck and are stopped, the patched ones refuse |
| `audit` | Makes every change again from the log, and checks that each build is the same |
| `took` | When each service was patched and by whom, and what the AI's work cost |
| `down` | Stops the app, and removes what it wrote |

## What is in `run/`

| Path | What it is |
|---|---|
| `services/` | The six services. `labels/older` is the version from before the supplier's library |
| `libraries/` | The library with the hole, the fixed one, and the supplier's |
| [notices/long-dates.yaml](../run/notices/long-dates.yaml) | The notice, with its date |
| [gate.yaml](../run/gate.yaml) | How many comparisons a build needs, and how long a risk may be accepted for |
| `requests/` | Each day's requests with their right answers, made by `scripts/make-requests.py` |
| `recordings/` | What the AI wrote, and what it cost. `scripts/record.py` records a new version, with your own key |
| `scripts/tour-*.sh` | The tours: `tour-written.sh`, `tour-caught.sh` and `tour-friday.sh` are the first three stories, `tour-week.sh` the whole week, and `tour-lib.sh` what they share |
| `slice0/` | The test that was run before anything else was built |
