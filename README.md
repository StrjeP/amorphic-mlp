# Amorphic Systems

Amorphic systems are built to change shape safely. Whilst exploring how to realise that, it became apparent that something more was emerging: a way for a system to look after itself, by proving its changes and earning the trust of the people responsible for it.

This project is where I am trying to build working examples in the open, and refine the ideas through experimentation. The thinking behind it is in a collection of articles, written with the help of an AI assistant, which change as I learn what is practical. Start with [the map of the series](https://medium.com/@stephen.james.price/amorphic-systems-a-map-of-the-series-and-why-its-one-idea-not-fourteen-5aad6932a998).

## The idea in a minute

Most systems need people to look after them. Somebody has to notice that a disk is filling up, that a job is done twice, or that a library has a security hole. Then somebody has to make the change, and a part that works is often left alone, because nobody can say what would break if it moved.

Here the system does more of that work itself. Trust is earned in two ways.

**A change earns its place:**

1. **Propose.** The system sees something that could be better, and proposes a change.
2. **Compare.** The new way does the same work beside the old one. Its answers are checked, and nobody is given them.
3. **Approve.** A person sees the evidence and decides.
4. **Switch, a little at a time where it can.** The old way stays ready until the new one has proved itself.

Some changes have nothing to compare with, such as deleting old data. A person is shown what those rest on instead.

**The system earns its freedom.** To begin with, it asks about every change. Once you have seen enough, you can approve several steps together, or say yes to one kind of change from now on. The same checks are still made each time, and you can take your approval back. In [Making room](demos/capacity/README.md), which plays out a year in a few minutes, you are asked four times. Another 475 changes are made without asking, because you had said yes to their kind.

Every change is on record, with its evidence and who approved it.

Changing shape is what makes this possible. Which program does a job, where it runs, and the order the work is done in can all change, so a better way can be tried beside the one in use.

**There is more to do.** Going back to the old way is still left to a person, and the system cannot yet tell you when its record is good enough to trust it with more. Both are ideas I would like to explore.

Each demo tells this with a small invented business: a price, a nightly report, a customer's complaint, a disk that is filling up, a library with a hole in it.

These words come up often:

| Word | What it means here |
|---|---|
| **Capability** | A job the system can do, such as converting a price, whoever does it |
| **Outcome** | What somebody wants in the end, such as a quote or last night's report |
| **Recipe** | The steps that give an outcome |
| **Catalogue** | What is known about: each capability, its versions and its recipes, including those that may no longer be used |
| **Inventory** | What actually exists: each real, particular thing that is available, and those that once were |
| **Shadow** | Running beside the version in use, to be compared. Nobody is given its answers |
| **Canary** | Answering a small share of real requests, to see how it does |
| **Evidence** | The record of those comparisons |
| **Governor** | The part that reads the evidence and proposes the next change. A person approves it |
| **Planner** | The part that works out a recipe from what each step needs and gives back |

**Nothing is forgotten.** A version that turned out to be wrong, or a service that has been retired, stays on record. It is marked as not to be used, so that nobody picks it by mistake, and what happened in the past can still be explained.

[Which document do I need?](docs/README.md) is the map of everything else.

## Where this stands

The demos below are finished. New ideas are being picked up again: see [what is finished, and what is left](docs/whats-left.md).

The intention is to realise a working Minimum Loveable Product by building demonstrations of capabilities. Each builds on the others, so the whole set of ideas never arrives at once. The demonstrations also aim to show how the approach travels: it isn't just applications.

- The code is lightly specified AI generated at the moment. When I have a walking skeleton that is loveable, the refinement will begin.
- This Readme is maintained by AI, as each demo is created, will try keep an eye on it to tame the AI verbosity/

## Quick start

The best place to begin is the foundation demo, about currency prices. It needs Docker, curl and jq, and takes about eight minutes. If you would rather begin with another subject, [choose a demo](#the-demos).

```bash
./pricing-demo tour
```

**Fluidity of shape, with safe evidenced change**: `pricing-calc` starts out as a Python service, gets re-implemented in Java, earns trust through shadow and canary traffic, and is then folded into the calling app the same way.

**The system proposes shapes based upon observation**: The second story takes about two minutes, with `./pricing-demo tour shortcut`. A planner finds a cheaper way to value an account from the contracts in the catalogue, and its recipe is proved in shadow before it is published.

To see why each step works, read [the deep dive](demos/pricing/docs/deep-dive.md). To run it one command at a time, follow [the guide](demos/pricing/docs/guide.md).

## The demos

Each demo is a working system that you can run on your own machine, and watch it change shape. Start with the one that interests you.

| Demo | Why run it | Run it | Time |
|---|---|---|---|
| **[Moving the work](demos/pricing/README.md)**<br>currency prices | Shows how logic can safely migrate between programming languages, from Python to Java, and then from a REST service to running in process. No customer is given a wrong price on the way. Leads to the system proposing a way to improve the application's performance itself, taking one job from 19 calls to 3. | `./pricing-demo tour` | 8 min |
| **[Reshaping the pipeline](demos/pipeline/README.md)**<br>a nightly sales report | Shows how a data pipeline can be optimised across the teams that share it. The system finds the checks that are repeated and the steps that can be merged, then proves that the report is unchanged. Leads to four teams' pipeline reading its data twice instead of eight times, and to pipelines that depend on outside companies. | `./pipeline-demo tour simple` | 1 min |
| **[Judging the answer](demos/agent/README.md)**<br>customer messages | Shows how an agentic AI workflow can be improved safely, when no two good answers are worded the same. An AI rewrites the prompts, and a change that would do a customer serious harm is held back, even when the overall score goes up. Leads to the system asking for a guardrail that nobody had built, and to better answers at about half the cost. | `./agent-demo tour` | 2 min |
| **[Making room](demos/capacity/README.md)**<br>a disk filling up | Shows how a system can predict that it will run out of disk three weeks ahead, and fix it before anything fails. It deletes or moves only what the data's owners allow, and buys more only as a last resort. Leads to a program that needed 125 MB of memory being replaced by one that uses 4. | `./capacity-demo tour` | 2 min |
| **[Patched by Friday](demos/forced-change/README.md)**<br>an urgent security fix | Shows how AI can help to patch a vulnerable library across many services, with changes that are deterministic and repeatable. The AI writes the change once, as rules short enough to review. Ordinary software then applies them, so the same rules on the same code always give the same result. Each patched service is proved beside the old one first. Leads to an audit that makes every change again, and gets the same build, byte for byte. | `./forced-change-demo tour` | 2 min |

The time is for the first tour. Every demo goes on with more stories, of about two minutes each, on its own page.

Every tour starts from nothing, and waits for you to press Enter. To clean up, use the same command with `down`, such as `./agent-demo down`. The first demo needs Docker, and the others Java 21. All need curl and jq, and the pipeline demo needs python3 too.

## Repository layout

The Java modules share one Gradle build at the repo root. The demo app depends on `:pricing-calc-core` as a project, so `mavenLocal()` isn't needed.

| Directory | What is in it |
|---|---|
| `framework/` | [The framework](framework/README.md), which knows nothing about any demo |
| `*-demo` (files) | One command for each demo |
| `demos/` | [The demos](demos/README.md), one folder each, all with the same shape |
| `docs/` | [The documents](docs/README.md) |


## Development

### Common commands

```bash
./gradlew build                                    # all Java modules
./gradlew :pricing-app:bootJar -PfoldIn=true       # step 4: core in-process
(cd demos/pricing/services/python && uv run pytest) # Python tests
(cd framework/present && uv run pytest)            # questions about the present, asked with NetworkX
```

### Versions and tags

There are a few tags on the repo used to help in the pricing demo.

There is only one tag namespace in a monorepo, so the Java bug/fix tags carry a prefix: `pricing-calc-java/v1.0` and `pricing-calc-java/v1.1`. A version names the behaviour, so Python and Java share them: Python 1.0, Java 1.0 (the planted bug, withdrawn) and Java 1.1 (the fix). The older tags `v2.0` and `v2.1` are kept for the Governor article (`mlp/102`).

### Framework (`framework/`)

At the moment the core is within this project intentionally not committed to a separate Framework project. The intention is to bounce the lightly specified code as the ideas start to take shape, as opposed to each concept being built in entirety before a demo is created. I've lost months on the build all the parts before writing a demo, so this is a reboot. Allowing the AI to do its thing, and using the light specifications to shape the skeleton to see if any new ideas appear.

It also should be noted, that the original idea was to build a collection of collaborating metadata systems, as opposed to building everything from scratch. In this project I am allowing the AI to magic up parts, to keep the dependencies low.




