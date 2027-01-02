# What is finished, and what is left

A review on 22 December 2026. This is the one list of what is left. When a plan and this page disagree, this page is right.

**The five demos are finished, and nothing is half built.** From 22 to 24 December no features were added, so that what is here could be made easy to read. New features are open again.

## Finished

| Demo | What it shows |
|---|---|
| [Moving the work](../demos/pricing/docs/article.md) | Pricing moves from a Python service to Java, and then inside the app, and each move is checked on live traffic first |
| [Reshaping the pipeline](../demos/pipeline/docs/article.md) | A nightly report gets a cheaper recipe, then comes to rest on [outside companies](../demos/pipeline/docs/article-work-you-dont-run.md), then on [other pipelines](../demos/pipeline/docs/article-one-late-file.md) |
| [Judging the answer](../demos/agent/docs/article.md) | AI steps are improved by proposals that are tested, tried and approved before a customer sees them |
| [Making room](../demos/capacity/docs/article.md) | A shortage of disk, then of memory, is seen coming and dealt with in time |
| [Patched by Friday](../demos/forced-change/docs/article.md) | One change, written once by an AI, is applied to six services and can be audited afterwards |

The framework beneath them (`framework/`) is finished as far as the demos need it. Six things go further, and no demo uses them yet: the part called `lens`, `docker-reader`, which looks at Docker through one, `front`, which lets a REST caller ask one of our modules, `making`, which proposes such a thing to the people it concerns, and asking for a version by how it can be called or by where it is. So is the [walking skeleton](history/walking-skeleton-plan.md), the plan it grew from: its status had not been brought up to date.

## Now: make it easy to read

There are about 196,000 words of documents here, and about 80,000 of them are plans: useful to whoever built this, and in the way of anybody else.

| | Step | Done when |
|---|---|---|
| 1 | **A way in.** The front page says what this is in plain words, and [a map](README.md) says which document is for whom | Done, 22 December 2026 |
| 2 | **Put the history away.** Finished plans move to [a folder of their own](history/README.md) | Done, 22 December 2026 |
| 3 | **One page for each demo.** Each demo's `README.md` is a short page, read in under five minutes: what it shows, how to run it, where to read more. The long pages are kept beside them, as the demo in detail | Done, 22 December 2026 |
| 4 | **Plain words throughout.** Each article and guide is read as a newcomer would, and any word used before it is explained is fixed. Done for all five demos, 22 December 2026. Still to come: a real newcomer trying it | Somebody who has never seen this can follow the demo they pick without asking |
| 5 | **The notes for AI assistants.** `CLAUDE.md` was over 11,000 words. Each part is now beside the code it describes, and [the main file](../CLAUDE.md) says where | Done, 22 December 2026 |
| 6 | **The code.** The words in the code match [the glossary](terminology.md), what the commands print is in plain words, and each part of the framework has a short page, starting from [one that says how they fit together](../framework/README.md) | Done, 23 December 2026 |
| 7 | **A folder for each demo.** The first feedback was that a demo's parts were hard to find: its program, its data and its guide were in three places, under different names. Each demo gets one folder, `demos/<name>/`, all with the same shape | Done, 23 December 2026. The framework's folder has a plainer name too: `framework/`, which was `amorphic-systems/` |
| 8 | **Short stories.** The tours were still long. Four of the demos are now told in short stories of one or two ideas each, and the first in one short tour. The reasons are in a deep dive beside each page | Done, 24 December 2026 |

The best test of step 4 is a real person: somebody new picks a demo and follows it while you watch where they stop. [One page](newcomer-test.md) says how to do it.

**What the first newcomer said,** 24 December 2026: it is interesting and feels clean, but it is still quite long. Our guess is that they are too busy for its length. The demos are still a useful way to show things, so this came next, and was done the same day:

- **Each demo says what it is about,** in its subject and not only its idea: currency prices, a nightly sales report, customer messages, a disk filling up, an urgent security fix. Somebody can start with the one that interests them.
- **The later demos link back.** Each page says in a few lines what it uses from the ones before, with a link to a simple explanation, for somebody who jumps ahead.

**What they said next,** about the summary table of the demos: they didn't like it. They expected it to say what the technology does and why the demo is worth running, such as "Shows how logic can safely migrate programming language, from Python to Java, and from REST to in process". So the table now does that for each demo. It says what the demo shows, then where it leads, and each demo's own page opens in the same way. The words are those an engineer would use, because that is who is reading.

The pages haven't been cut any shorter. The hope is that a busy reader can now take one demo and stop. The next newcomer will show whether that is enough.

## Waiting

These are ideas, not promises. Nothing depends on them.

**The first demo**

- **Versions of the spec.** The first demo is to become two stories, and the first should end with a better spec than it began with. [A plan, agreed in outline,](spec-versions-plan.md) gives the spec versions of its own, lets a build show which ones it meets, and adds a *deprecated* state. The first three steps are built: the spec has entries of its own, one with a known problem can be deprecated, and each running build is sent the test cases to show which versions it meets. What is left is to tell the story with them.
- **Bringing pricing inside the app with no restart that anybody notices.** Today that move rebuilds and restarts the app. The new build could run beside the old one and take over once it has proved itself.

- **Going back without being asked.** A person can approve a whole move at once, and one answer that differs stops it. But the version goes on answering the share of customers it has reached until a person moves them back. An approval could say that it may go back by itself.

**The shared governor** ([follow-ups](history/shared-governor-plan.md#follow-ups)). The governor is the part that proposes changes.

- The pricing demo's proposals take the same shape as the other demos'.
- Each demo keeps its rules in a file, as the pricing demo does.
- Decisions are shown the same way in every demo.
- Each kind of proposal gets an address, and decisions are kept in a store.

**The framework**

- **An inventory that remembers.** The rule is that [the inventory never forgets](terminology.md): what was available stays on record, marked as not to be used. The catalogue does this today. In the first demo, so does the inventory, for each version that runs as a service. For the rest, the past has to be read from other records: what answered each request, what was decided and what was delivered.
- **Lenses:** seeing one thing with only the details that a task needs, as a doctor and a garage see the same person differently. Reading an old format as a new one is one use, and the app's own entry in the catalogue waits for it. [The spec](specs/08-lenses.md) is agreed, and [the first step](../framework/lens/README.md) is built: one invented person, seen by different people for different purposes. The first real use is built too: [what Docker says of a computer](../framework/docker-reader/README.md), without the passwords. The next would be that entry.
- **Routing by stage:** a version on trial is sent only the traffic its stage allows.
- **The planner:** choosing between plans by how well their steps share one pass over the data, and reusing groups of steps.
- **An address form of our own, in place of `pkg:`.** There may be more than one store of what is known, and where two of them touch, each side may share its concepts with the other. An address would then have to say whose name it is, and to go deeper than one step. [The note](specs/01-consistent-addressing.md#when-realms-touch) is for the future, and nothing is decided.
- **From the early plan:** how addresses are written, a gate that checks which cases were seen as well as how many, and decisions that would stand up to an audit. [The list](history/walking-skeleton-plan.md#what-became-of-the-open-items) says where each stands.

**The Concierge.** A caller can already say what it needs, such as a Java version or an old one, and be told which running version to use: `./pricing-demo ask python 100` ([the spec](specs/07-the-concierge.md)). Two ideas come next.

- **Recipes of parts.** [Spec 10](specs/10-recipes-instances-and-resources.md) has four steps, and all are built in the framework. One version can run in several places, one recipe can use what another makes ([the composer's page](../framework/composer/README.md) has a lasagne that needs a sauce), and a caller can be sent to [the nearest one](../framework/concierge/README.md#the-nearest-one). The last step was a recipe for something that stays, such as a service, with one ingredient left open. When nothing running suits a caller, [what could be made](../framework/making/README.md) is tested and proposed, and two people decide. One of them starts it, and callers are sent to it. It belongs to whoever asked for it, who can share it, hand it over or give it up. A team that isn't allowed to share it can have one of its own. Whoever asks can say the most memory, processors and starting time they will allow, but not yet a price. When a part has a new version, what was made from the old one is found, tested again and replaced. What is started can only be reached from the same computer. Everybody is trusted in this version, so nothing checks who is calling or who agreed. The full version will need them to identify themselves. No demo uses any of this yet, and Docker is the only platform that can be asked where things are. For the demos, each service would need a label that says which instance it is.
- **An answer made of several parts.** Somebody asks for a price over REST, from the pricing module written in Java. If no single thing is all of that, the system could propose several parts that together are, such as the module with a REST layer in front. [The spec](specs/09-answers-made-of-parts.md) is agreed, and three steps are built. The catalogue can record every way that a version can be called. A request can say how it will be asked as well as what does the work, and a no then says what could be put together. So is the third, a recipe that puts a REST layer in front of a module, for a kitchen. The next is a real one: `positions`, which lists what an account holds. It has to become a file of its own first, and it touches the first demo. No demo uses any of this yet: once the newcomer has finished, the first demo's catalogue can say that its Java service answers over REST too.

**The agent demo** ([questions](history/agent-pipeline-demo-plan.md#questions))

- An anonymiser that finds card numbers written with spaces. It misses them on purpose today, so that the check after it has something to catch.
- The smaller model on the `extract` step has four kinds of ticket left to record. The story no longer needs them.
- Whether the judge of a reply's wording may ever hold a change by itself.

**Parked:** a demo of [work planned back from objectives](objectives-demo-plan.md). It has a draft plan, and nothing is built.

How far the code has come against the articles that started it is in [the series and the code](series-comparison.md).
