# Amorphic Systems

Amorphic systems are built to change shape safely and this project is where I am trying to build working examples in the open, whilst refining the ideas through experimentation.

The ideas that underpin this approach have evolved over the years, I've worked with AI Assistant to try turn my sometimes chaotic tumbling thoughts into a collection of articles. These articles are part of a digital garden with changes appearing when I get a chance and learn what is practical. Start with [the map of the series](https://medium.com/@stephen.james.price/amorphic-systems-a-map-of-the-series-and-why-its-one-idea-not-fourteen-5aad6932a998).

## Where this stands

The intention is to realise a working Minimum Loveable Product by building demonstrations of capabilities. Each builds on the others, so the whole set of ideas never arrives at once. The demonstrations also aim to show how the approach travels: it isn't just applications.

- The code is lightly specified AI generated at the moment. When I have a walking skeleton that is loveable, the refinement will begin.
- This Readme is maintained by AI, as each demo is created, will try keep an eye on it to tame the AI verbosity/

## Quick start

The best place to begin is the foundation demo. It needs Docker, curl and jq, and takes about ten minutes:

```bash
./pricing-demo tour
```

**Fluidity of shape, with safe evidenced change**: `pricing-calc` starts out as a Python service, gets re-implemented in Java, earns trust through shadow and canary traffic, and is then folded into the calling app the same way.

**The system proposes shapes based upon observation**: Then a planner finds a cheaper way to value an account from the contracts in the catalogue, and its recipe is proved in shadow before it is published. 

For the full plan, see [docs/amorphic-mlp-plan.md](docs/amorphic-mlp-plan.md). For the high-level narrative, see [docs/story.md](docs/story.md).



## The demos

There are demos, at the moment 5, each adding a capability to the one before. Four are finished, and one has a part still to build. They will keep growing, towards the full system, its tooling, and how others extend it.

| Demo | What the system does | Tour | Time | Needs |
|---|---|---|---|---|
| **Moving the work** | Moves a pricing capability from Python to Java and then into the app that calls it, proving each move on live traffic before it serves anyone | `./pricing-demo tour` | ~10 min | Docker, curl, jq |
| **Reshaping the pipeline** | Proposes the shape: finds a cheaper way to build four teams' nightly report | `./pipeline-demo tour`, `./pipeline-demo tour partners` and `./pipeline-demo tour network` | ~5, ~8 and ~4 min | Java 21, curl, jq, python3; uv for the second |
| **Judging the answer** | Adds what is missing: judges prompt-based steps and proposes a new safeguard when the evidence says the shape is unsafe | `./agent-demo tour` | ~10 min | Java 21, curl, jq |
| **Making room** | Sees a shortage coming and makes room with the cheapest thing the data's own specification allows | `./capacity-demo tour` and `./capacity-demo tour memory` | ~5 min each | Java 21, curl, jq |
| **Patched by Friday** | Changes by a date: an AI writes the change once, as rules, and plain software applies it to every service | `./forced-change-demo tour` | ~7 min | Java 21, curl, jq |
| WIP | Pipeline | ? | ? |


## Repository layout

The Java modules share one Gradle build at the repo root. The demo app depends on `:pricing-calc-core` as a project, so `mavenLocal()` isn't needed.


## Development

### Common commands

```bash
./gradlew build                                    # all Java modules
./gradlew :amorphic-demo-app:bootJar -PfoldIn=true # step 4: core in-process
cd pricing-calc-py && uv run pytest                # Python tests
cd amorphic-systems/present && uv run pytest       # questions about the present, asked with NetworkX
```

### Versions and tags

There are a few tags on the repo used to help in the pricing demo.

There is only one tag namespace in a monorepo, so the Java bug/fix tags carry a prefix: `pricing-calc-java/v1.0` and `pricing-calc-java/v1.1`. A version names the behaviour, so Python and Java share them: Python 1.0, Java 1.0 (the planted bug, withdrawn) and Java 1.1 (the fix). The older tags `v2.0` and `v2.1` are kept for the Governor article (`mlp/102`).

### Framework (`amorphic-systems/`)

At the moment the core is within this project intentionally not committed to a separate Framework project. The intention is to bounce the lightly specified code as the ideas start to take shape, as opposed to each concept being built in entirety before a demo is created. I've lost months on the build all the parts before writing a demo, so this is a reboot. Allowing the AI to do its thing, and using the light specifications to shape the skeleton to see if any new ideas appear.

It also should be noted, that the original idea was to build a collection of collaborating metadata systems, as opposed to building everything from scratch. In this project I am allowing the AI to magic up parts, to keep the dependencies low.




