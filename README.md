# Amorphic Systems

Amorphic systems are built to change shape safely and this project is where I am trying to build working examples in the open, whilst refining the ideas through experimentation.

The ideas that underpin this approach have evolved over the years, I've worked with AI Assistant to try turn my sometimes chaotic tumbling thoughts into a collection of articles. These articles are part of a digital garden with changes appearing when I get a chance and learn what is practical. Start with [the map of the series](https://medium.com/@stephen.james.price/amorphic-systems-a-map-of-the-series-and-why-its-one-idea-not-fourteen-5aad6932a998).

## The idea in a minute

Most systems are hard to change. A part that works is left alone, because nobody can say what would break if it moved.

Here, a system may change its own shape: which program does a job, where it runs, and in what order the work is done. What keeps that safe is that a new way of doing a job has to earn its place:

1. **Propose.** The system sees something that could be better, and proposes a change.
2. **Compare.** The new way does the same work beside the old one. Its answers are checked, and nobody is given them.
3. **Approve.** A person sees the evidence and decides.
4. **Switch, a little at a time where it can.** The old way stays ready until the new one has proved itself.

A change with nothing to compare it with, such as deleting old data, still waits for a person who can see what it rests on.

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

The demos below are finished. The work now is to make them easy to follow, with no new features: see [what is finished, and what is left](docs/whats-left.md).

The intention is to realise a working Minimum Loveable Product by building demonstrations of capabilities. Each builds on the others, so the whole set of ideas never arrives at once. The demonstrations also aim to show how the approach travels: it isn't just applications.

- The code is lightly specified AI generated at the moment. When I have a walking skeleton that is loveable, the refinement will begin.
- This Readme is maintained by AI, as each demo is created, will try keep an eye on it to tame the AI verbosity/

## Quick start

The best place to begin is the foundation demo, about currency prices. It needs Docker, curl and jq, and takes about ten minutes. If you would rather begin with another subject, [choose a demo](#the-demos).

```bash
./pricing-demo tour
```

**Fluidity of shape, with safe evidenced change**: `pricing-calc` starts out as a Python service, gets re-implemented in Java, earns trust through shadow and canary traffic, and is then folded into the calling app the same way.

**The system proposes shapes based upon observation**: Then a planner finds a cheaper way to value an account from the contracts in the catalogue, and its recipe is proved in shadow before it is published. 

To see why each step works, read [the deep dive](demos/pricing/docs/deep-dive.md). To run it one command at a time, follow [the guide](demos/pricing/docs/guide.md).

## The demos

There are five demos, and all are finished. Each has a subject of its own, so you can start with the one that interests you: the later ones link back to anything they use from an earlier one. Every tour starts from nothing, waits for you to press Enter, and cleans up with the same command and `down`, such as `./agent-demo down`.

| Demo | What it is about | What the system does | Tour | Time | Needs |
|---|---|---|---|---|---|
| [Moving the work](demos/pricing/README.md) | **Currency prices** given to customers | Moves the pricing from Python to Java and then into the app that calls it, proving each move on live traffic first | `./pricing-demo tour` | ~10 min | Docker, curl, jq |
| [Reshaping the pipeline](demos/pipeline/README.md) | **A nightly sales report** from six shops | Finds a cheaper way to make it | `./pipeline-demo tour simple` | ~1 min | Java 21, curl, jq, python3 |
| [Judging the answer](demos/agent/README.md) | **Customer messages** answered by an AI | Judges each AI step, and proposes a safeguard when one is missing | `./agent-demo tour` | ~2 min | Java 21, curl, jq |
| [Making room](demos/capacity/README.md) | **A disk filling up** | Sees the shortage coming, and makes room in the cheapest way the data's owners allow | `./capacity-demo tour` | ~2 min | Java 21, curl, jq |
| [Patched by Friday](demos/forced-change/README.md) | **An urgent security fix** | An AI writes the change once, as rules, and plain software applies it to every service | `./forced-change-demo tour` | ~2 min | Java 21, curl, jq |

All but the first have more stories, of about two minutes each, on their pages.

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




