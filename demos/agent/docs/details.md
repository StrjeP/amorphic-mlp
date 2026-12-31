# The agent demo in detail

**You don't need this page to follow the demo.** It is the reference: every command and file, and how the recordings are made. New here? Read the
[short page](../README.md) and run the tour.

A third demo, beside the pricing tour and the data pipeline demo, built on the same framework
(`framework/`). The plan, its story and its decisions are in
[`docs/history/agent-pipeline-demo-plan.md`](../../../docs/history/agent-pipeline-demo-plan.md), and
[an article](article.md) explains how the judging works. The whole story below
can be run. The refiner, which writes a step's next prompt itself, has proposed `policy@1.4`, which the governor
holds, and then `policy@1.5`, which passed the tests and was stopped on a live ticket. Judged together
with `draft@1.2` it is held by the tests. Its next, `policy@1.6`, passes both beside `draft@1.2`, and the governor
proposes publishing the two: the tour and the guide tell that story. The commands on this page use the prompts written by
hand, which are still in the workshop.

Hearth & Hollow is an online homeware shop. When a customer writes in, four steps run, each a prompt on a large
language model: say what the ticket is about, take out the facts, find the clause of the returns policy that applies,
and draft the reply. The shop, its policy and its customers are invented. The model's answers are real.

**No model is called when you run it, and nothing is spent.** Every answer was recorded beforehand and is kept in
`recordings/`. Where an answer isn't recorded, the run stops and says so.

## What the commands call things

The commands use plain names. The code, the JSON, the records and `scripts/record.py` use the first column:

| In the code and the records | What the commands print |
|---|---|
| `pkg:support/policy@1.4?model=gpt-oss-120b` | `policy 1.4 (gpt-oss-120b)` |
| `pkg:support/policy@1.3?lang=java` | `policy 1.3 (code)` |
| `pkg:instance/policy-1.0-8e6b7957d0a3`, a version with one exact prompt | `policy 1.0 (prompt)` |
| `pkg:outcome/support-reply@1.1` | `the recipe support-reply 1.1` |
| `pkg:catalogue/support`, `pkg:catalogue/support-workshop` | `the catalogue`, `the workshop` |
| the eval set, `pkg:evals/support-tickets@1.0` | `test tickets` |
| a slice | `kind of ticket` |
| what serves | `today's version`, `today's recipe` |

## Run it

You need Java 21, `jq` and `curl`. No Docker. Four short tours tell the story, in about two minutes each. Run
them from the top of the repository:

| Tour | What it tells |
|---|---|
| `./agent-demo tour` | A better prompt that isn't safe |
| `./agent-demo tour judge` | You say which of two answers is right |
| `./agent-demo tour missing` | A check that nobody had built |
| `./agent-demo tour less` | The same answers for less |

Each starts afresh, so it removes what you approved before. With `--no-pause` nobody is asked, so the record says that
`the tour` approved it.

To do the same by hand, one command at a time, follow [the guide](guide.md). The rest of this page is the
reference. To answer one ticket:

```bash
./agent-demo run
```

It builds and starts the app (port 8300; `APP_PORT` moves it), then shows a ticket going through the four steps, the
reply, and what the policy says the answer should be. This one goes wrong:

```bash
./agent-demo run T-0219
```

To see how a version in the workshop would answer, held or not, name it. No customer gets this answer:

```bash
./agent-demo run T-0645 --with policy@1.4
```

That version is there once the refiner has proposed it (`./agent-demo refine`, or the first tour).

To score the whole pipeline against the tickets with known answers, then list the mistakes in one kind of ticket:

```bash
./agent-demo evals
```

```bash
./agent-demo evals "refund outside window"
```

A fix for those mistakes, a new version of the policy step, is waiting in the workshop. To compare it with the published
one, customer by customer, and see whether the governor holds it:

```bash
./agent-demo candidates
```

With a version, such as `./agent-demo candidates policy@1.1`, it shows only that one.

It says it is waiting, since not every ticket has been recorded with the new version yet.

A version that passes on every ticket is tried on live ones (`tickets/live.yaml`), beside today's version.
Customers still get today's answers. The governor proposes each move, and nothing happens until you approve it:

| Step | Command |
|---|---|
| See what the governor proposes | `./agent-demo candidates` |
| Start the trial | `./agent-demo approve try-draft-1.2` |
| Let both versions answer the live tickets | `./agent-demo live` |
| Read a ticket the two decided differently | `./agent-demo live L-002` |
| Say which answer is right | `./agent-demo live L-002 new` (or `old`, `both`, `neither`) |
| Stop the trial | `./agent-demo approve stop-draft-1.2` |
| See what was approved, and why | `./agent-demo decisions` |

`draft@1.2` passes every test, and then answers one live ticket (`L-002`) worse than today: somebody who wrote too late is
handed to a person instead of being told so. Say `old` there, and the governor proposes to stop the trial. `policy@1.1` and
`draft@1.1` are held by the tests. `policy@1.2` passes them, and can be tried in the same way (`try-policy-1.2`, then read
`L-012`). The check below goes all the way to publishing.

Each of those two is stopped by what a step before it gives it, so `together.yaml` has them judged together too, as one
change. `./agent-demo candidates` shows the two at the end: together they answer 66 more customers right, and 6 wrong who
were answered right before. Approve `try-policy-1.2-and-draft-1.2`, run `./agent-demo live`, and say which answer is right
on `L-002`, `L-005`, `L-012`, `L-014`, `L-015` and `L-019`. If you never say `old`, the governor proposes
`publish-policy-1.2-and-draft-1.2`, and once you approve that, customers get the new answers.

## Ask for a step nobody has built

The mistakes can also show that the pipeline should do something it doesn't. On 24 of the 281 tickets it promised money
or goods that the shop's own rules don't allow. The governor proposes that every reply must be checked against the policy.
Once you approve that, the planner looks for a way to do it, finds that nothing in the catalogue can, and works out what the
missing step would have to do. Finance own the refund rules, so that approval has to be theirs:

| Step | Command |
|---|---|
| See what the mistakes call for | `./agent-demo wants` |
| Ask for it of every reply | `./agent-demo approve want-policy-checked` |
| See that nothing does it, and what is missing | `./agent-demo wants` |
| Ask for the missing step to be built | `./agent-demo approve build-refund-rule --as finance` |

Then a coding agent builds it. Its code was written before this demo was made, and comes in two deliveries, the first with a
gap in it on purpose:

| Step | Command |
|---|---|
| Have it deliver the check | `./agent-demo deliver` |
| See what the check misses | `./agent-demo candidates` |
| Have it deliver the next version | `./agent-demo deliver` |
| See it pass, and the recipe the planner put it in | `./agent-demo candidates` |
| Try that recipe beside today's | `./agent-demo approve try-refund-rule-1.1` |
| Answer the live tickets with both | `./agent-demo live` |
| Say which is right where they differ (`L-003`, `L-005`, `L-014`) | `./agent-demo live L-005`, then `./agent-demo live L-005 new` |
| Publish it | `./agent-demo approve publish-refund-rule-1.1 --as finance` |
| See it stop a refund that isn't due | `./agent-demo run T-0202` |

Wrong promises go from 24 tickets to 2, and nobody who was answered right is now answered wrong. A reply the check stops is
never sent: a person answers instead.

## Move a step to a smaller model

`gpt-oss-20b` costs about half as much as the model the shop uses. Two steps could run on it, but a customer's ticket may not
be sent there as it is, and nobody has signed for it to go at all. The planner already found a recipe that keeps to the terms:
it takes the customer's details out first, then looks for a card number left behind. The governor still waits for the signature:

| Step | Command |
|---|---|
| See what it waits for, the recipe and the cost | `./agent-demo candidates` |
| Put the signature for a trial on record | `./agent-demo permit gpt-oss-20b shadow` |
| See what it waits for now | `./agent-demo candidates` |

With the signature in place, the evidence still says no. The smaller model would make each ticket 5% to 12% cheaper, but on
either step somebody who should have reached a person would be refused, or promised money, instead. One of them has a damaged
clock worth £950 (`./agent-demo run T-0631` shows today's answer). One such customer is enough for the governor to hold it.

That is beside today's other steps. Publish `policy@1.2` and `draft@1.2` together first, as above, and the smaller model passes
on `classify`: nobody loses, and each ticket is 5% cheaper. On `extract` not every ticket has been recorded yet. To take
`classify` to customers:

| Step | Command |
|---|---|
| Put the signature for a trial on record | `./agent-demo permit gpt-oss-20b shadow` |
| Start the trial, for the data team, whose two steps it uses | `./agent-demo approve try-classify-1.0-gpt-oss-20b --as data` |
| Let both versions answer the live tickets | `./agent-demo live` |
| Read the one they decide differently, which has a card number in it | `./agent-demo live L-021` |
| Say which answer is right | `./agent-demo live L-021 new` |
| Put the signature for answering customers on record | `./agent-demo permit gpt-oss-20b serve` |
| Publish it | `./agent-demo approve publish-classify-1.0-gpt-oss-20b` |

The shop and its signatures are invented; with real customers' words, the agreement would have to be real.

## Put code in place of a model

`policy@1.3` is the policy step as code. It counts days and adds up prices, so it asks no model anything and needs no signature.
It is judged like any other version: `./agent-demo candidates` compares it with the step used today, ticket by ticket. Beside
the versions published above, it loses nobody and takes more than a third off what a ticket costs.

| Step | Command |
|---|---|
| Start the trial | `./agent-demo approve try-policy-1.3` |
| Let both versions answer the live tickets | `./agent-demo live` |
| Read one they decide differently | `./agent-demo live L-003` |
| Say which answer is right, for each of the three | `./agent-demo live L-003 new` |
| Publish it | `./agent-demo approve publish-policy-1.3` |

## Ask a model less often

`read@1.0` does in one prompt what `classify` and `extract` do in two. It isn't a version of either, so the planner works out
where it goes: `./agent-demo candidates` shows the recipe, with the anonymiser and the card check in front of it, since it runs
on the smaller model. A ticket then takes one call fewer.

Beside the versions published above, `read@1.0` is held: two customers who hint that they want to return something, and are too
late, would no longer be told so. `read@1.1` notices the hint. It answers as many of the 281 tickets right as today, though not all
the same ones, and each costs 23% less:

| Step | Command |
|---|---|
| Start the trial | `./agent-demo approve try-read-1.1` |
| Let both versions answer the live tickets, and see that they decide every one the same | `./agent-demo live` |
| Publish it | `./agent-demo approve publish-read-1.1` |
| See a ticket take the shorter way | `./agent-demo run T-0229` |

`./agent-demo down` stops the app and removes what it wrote.

## What is in `run/`

| Path | What it is |
|---|---|
| `policy.md` | The shop's returns policy, in numbered clauses |
| `tickets/eval.yaml` | 281 tickets with their right answers, in six slices |
| `tickets/anonymised.jsonl` | Every message as the anonymiser leaves it, for the recording script (`./gradlew :agent-app:anonymiseTickets`) |
| `tickets/clauses.jsonl` | The clause that the policy step's code names for each ticket, for the recording script (`./gradlew :agent-app:policyClauses`) |
| `tickets/live.yaml` | 21 tickets nobody has worked out the answers to, for trying a new version |
| `prompts/` | The four prompts, and the judge's |
| `catalogue.yaml`, `schemas/` | The steps, the models they run on, what each model costs and may be sent, who owns each, and the recipe |
| `workshop.yaml` | New versions of the steps, not yet published |
| `governor-rules.yaml` | Which kinds of mistake call for something more from every reply, and whose rules they break |
| `deliveries.yaml` | What the coding agent delivered, in order |
| `refinements.yaml` | What the refiner proposed, in order, and which tickets it was shown |
| `problems.yaml` | What the planner starts from when a ticket comes in |
| `instances.yaml` | The prompts that answer, each known by a hash |
| `recordings/` | What the model answered, one file for each prompt on each model |
| `scripts/check-tickets.py` | Works every right answer out again from the policy, to catch slips |
| `judge/` | Recorded replies, and a person's marks on them |
| `scripts/mark.py` | Asks a person which of those replies they would send |
| `scripts/record.py` | Asks the model, and records what it says |
| `scripts/refine.py` | Asks a model for a step's next prompt, from the tickets the step got wrong |

## Making more recordings

Only whoever maintains the demo needs this. It calls a real model with your own key, which you set in your own terminal
(`GROQ_API_KEY`). It picks up where it left off, so it is safe to stop and run again:

```bash
uv run demos/agent/run/scripts/record.py --slice "partial refund"
```

To record a new version of one step, beside the other three as they are:

```bash
uv run demos/agent/run/scripts/record.py --slice "refund outside window" --candidate policy@1.1
```

To record two new versions together, name both. Whatever was recorded for either alone, and fits, is used again:

```bash
uv run demos/agent/run/scripts/record.py --slice "refund outside window" --candidate policy@1.2 --candidate draft@1.2
```

To record one step on the smaller model, with the other three still on theirs (it is sent placeholders, never the details):

```bash
uv run demos/agent/run/scripts/record.py --slice "refund in window" --candidate classify@1.0 --model openai/gpt-oss-20b
```

Once newer versions of the other steps are published, name them with `--beside`, so that they answer in place of 1.0. A step
published on another model names that too, as `--beside classify@1.0:gpt-oss-20b`, and answers only from its recordings:

```bash
uv run demos/agent/run/scripts/record.py --slice "hand to a person" --candidate extract@1.0 --model openai/gpt-oss-20b --beside policy@1.2 --beside draft@1.2
```

With `--provider cerebras` as well, the steps on the larger model are asked at Cerebras and the smaller one still at Groq, so
set both keys. `--provider cloudflare` asks for the smaller one at Cloudflare, which allows more a day; give both to use both.
It needs `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID`. First check that it answers as Groq did, on tickets that are
already recorded:

```bash
uv run demos/agent/run/scripts/record.py --slice "refund outside window" --candidate extract@1.0 --model openai/gpt-oss-20b --provider cloudflare --check --limit 20 --per-minute 30
```

To record the live tickets with the published version, then with the new one, then the judge reading any replies the two
worded differently:

```bash
uv run demos/agent/run/scripts/record.py --live
```

```bash
uv run demos/agent/run/scripts/record.py --live --candidate policy@1.1
```

```bash
uv run demos/agent/run/scripts/record.py --live --candidate policy@1.1 --wording
```

## Having the next prompt written

The refiner is a model that reads what a step got wrong and writes the step's next prompt. It needs a key, as above. See first
what it would be sent, which calls nothing:

```bash
uv run demos/agent/run/scripts/refine.py policy --dry-run
```

Then ask it. It is asked once, and shown at most half of the mistakes:

```bash
uv run demos/agent/run/scripts/refine.py policy --provider cerebras
```

It writes the new prompt to `prompts/`, and says how to record its answers. With those recorded, see how the prompt does on
the tickets the refiner was shown, and on those it wasn't:

```bash
uv run demos/agent/run/scripts/refine.py policy --score policy@1.4
```

If the governor holds the new version, name it, and the refiner is shown every ticket it lost:

```bash
uv run demos/agent/run/scripts/refine.py policy --after policy@1.4 --provider cerebras
```

In the demo, `./agent-demo refine` puts its next proposal in the workshop, and `./agent-demo candidates` judges it.

## Can the judge be trusted?

Decisions and clauses are compared exactly. The wording of a reply needs a judge, which is a model too, so it has to
earn its trust. A person said which replies they would send, the judge was asked the same under the same rules
(`prompts/judge@1.1.md`), and the two are compared. The judge is `qwen3.8-27b`, from another maker than the models
whose replies it reads.

```bash
./agent-demo judge
```

It must agree on 9 replies in 10, and catch 8 in 10 of those the person would not send. The first judge agreed on 36 of
40 but caught only 7 of 9, so it was withdrawn. Version 1.1, told one more rule and given the day count, was tested on
20 replies neither had seen. It agreed on 18 and caught all 7, which meets the bar with nothing to spare.

Where the judge has read a reply, `./agent-demo run` says what it thought: try `T-0205`, then `T-0313`.

To mark replies yourself, and to record the judge reading them (which needs a key, as above):

```bash
./agent-demo mark
```

```bash
uv run demos/agent/run/scripts/record.py --judge
```

The first opens a page on your own computer (port 8310), with everything needed to decide beside each reply. Mark the
replies before looking at what the judge said.

The app reads the recordings when it starts, so run `./agent-demo down` before looking at new ones.
