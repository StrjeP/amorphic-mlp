# Seeing the Shape: Plan

**Status: slices 0 to 3 built, 20 December 2026.** The idea of drawing the topology, and of looking at NetworkX for it, is the user's. The rest are suggestions.

## Intention

The pricing demo changes the shape of a running system: a Python service, then Java beside it, then one Java app. The reader is told this in words and tables. **They should be able to see it.**

The pictures must come from what the demo recorded while it ran, not from what we meant to happen. A picture drawn by hand shows the intention. This one is evidence.

## What the reader sees

One web page, opened from a file. Each shape the system really had is a small picture, in the order it happened:

```text
 Before                 Java on trial            Python retired         One app
 ┌─────┐   ┌────────┐   ┌─────┐   ┌────────┐     ┌─────┐   ┌──────┐     ┌────────────┐
 │ app │──▶│ Python │   │ app │──▶│ Python │     │ app │──▶│ Java │     │ app        │
 └─────┘   └────────┘   └─────┘   └────────┘     └─────┘   └──────┘     │  ┌──────┐  │
                           ┆      ┌────────┐                            │  │ Java │  │
                           └┄┄┄┄┄▶│ Java   │                            │  └──────┘  │
                                  └────────┘                            └────────────┘
```

- A **solid line** is the answer that was used. A **dotted line** is one that was only compared.
- A box **inside** the app runs in the app. A box outside is a separate service.
- Under each picture: what changed from the one before, when, how many requests ran on it, and who decided.

## What is already recorded

This was checked in the code. The framework needs no change to draw the pictures.

| The picture needs | Where it is |
|---|---|
| Who called, what answered, and whether its answer was used or compared | `topology.jsonl`: each shape once, each step with its role |
| Inside the app or a separate service | The same: each role's `binding` is `local` or `remote` |
| When each shape ran, and how often | The same: one line for every call, with its time |
| Who decided, and why | `decisions.jsonl` |
| Which step feeds which (account report only) | The recipes in `catalogue.yaml` |

Three things to take care with:

- **Calls are not requests.** One quote writes several lines, so the page must count requests and not lines.
- **Table numbers start again** when the app is redeployed. Shapes are put in order by time.
- **A canary is two shapes at once:** most requests go one way and some the other. The page shows them as one step with two paths.

## Two names for every box

Each box shows both, because they answer different questions (spec 01):

| | What it says | Example | Comes from |
|---|---|---|---|
| **Logical** | What it is | `pkg:amorphic/pricing-calc@1.1?lang=java` | The catalogue |
| **Physical** | Which one it is | `java-pricing-v1.1`, or `demo-app-foldin/pricing-calc` inside the app | The inventory's declared instances; a part inside the app is named after its host |

Every recorded role already has both, and the physical one says which logical one it `realises`. The logical name is an address everywhere. **The physical name is not: it is plain text.** Spec 01 decided that it should have an address of its own, and spec 03 left how to write one for later. Two gaps turned up when this was checked:

- **The app has no catalogue entry.** It says it realises `pkg:amorphic/demo-app@0.1?lang=java`, and the catalogue doesn't list that.
- **One physical name can stand for two versions.** In the pipeline demo, `pipeline-app/reporting-sum-by-region` is both 1.0 and 1.1. The picture would draw them as one box.

### Parked: one way to name things

**Decided by the user, 20 December 2026:** the destination is that every physical thing is named by an address everywhere, in place of the plain name. **It waits, to be looked at again in the week of 21 December 2026.** (Taken up on 20 December 2026: [instance-addresses-plan.md](instance-addresses-plan.md).) The pictures go first, knowing that some of this work will be done again.

| | Today | As an address |
|---|---|---|
| A service | `java-pricing-v1.1` | `pkg:instance/java-pricing-v1.1` |
| A part inside the app | `demo-app-foldin/pricing-calc` | `pkg:instance/pricing-calc-1.1?host=demo-app-foldin` |

- **What it needs:** no change to what an address may contain. `instance` is a kind of its own, so a search of the catalogue never finds a physical thing by mistake. A part's name gains its version, and the app gets a catalogue entry, which closes both gaps.
- **What it touches:** about 34 source files, 24 tests, the Python service, `instances.yaml`, `compose.yaml`, specs 01 and 03, and most guides. Messages between services change, so `pkg:schema/instance` needs a new version, and every recorded shape gets a new hash.
- **To settle:** whether records from earlier runs are converted or read both ways, and how a part inside a part is written.
- **A smaller step on the way,** if wanted: keep the plain name and work the address out from it. Few files, and no change to the messages.

**Until then** the pictures use the names as recorded, with a box for each pair of names, so the second gap can't mislead. The tool reads names in one place, so there is one place to change.

## Suggested

1. **A separate, small Python tool that only reads.** It lives with the pricing demo, and the framework never depends on it.
2. **It draws SVG itself.** The shapes are small, and we already draw the articles' pictures this way. Nothing to install, and the page works without a network.
3. **NetworkX waits.** It is better at questions than at drawing. It earns its place in slice 3, if we want to ask one.
4. **A recorded run is kept in the repo,** so the page can be seen without Docker or waiting for the tour. The page says which run it shows.
5. **The page shows what ran, even if it is untidy.** A step that had no requests has no picture, and the page says so.

## Slices

| Slice | What it adds | Done when |
|---|---|---|
| 0 | **A test.** Run the pricing tour once, keep its records, and draw three shapes from them | You can tell what changed without being told |
| 1 | **The quote's story.** Every shape in order, with what changed, when, how many requests and who decided. `./demo picture` makes the page from your own run | The page matches the recorded decisions, step by step |
| 2 | **The account report.** Its steps in order, and the planner's cheaper recipe beside the old one | One call for each holding becomes one call for all of them, and you can see it |
| 3 | **A question.** "If this went away, what would stop?", answered under each box. In plain Python: NetworkX goes to a larger demo instead (Progress) | Each box says what used its answer |

We stop after slice 0 if the pictures don't help.

## Out of scope

- **Live pictures.** The page shows a finished run and doesn't update itself.
- **The other demos.** The pipeline is the natural next one, since teams' steps become one pass there. Its records have the same form, though older runs use an earlier word for the serving role.
- **Editing.** Nothing can be changed from the page.

## Open question

**Where should the pictures be seen first?** The suggestion is the page alone. They could later replace the hand-drawn ones in the article [*Moving the work*](../articles/what-this-demo-shows.md).

## Progress

| Slice | Notes |
|---|---|
| 0 | Built 20 December 2026. `amorphic-demo-env/scripts/picture.py` reads `.run/records/topology.jsonl` and writes `.run/picture.html`; `--list` names every shape, `--shapes 1,4,12` draws some of them. Plain Python, nothing to install. The whole pricing tour gave 12 shapes for a quote, over 32,804 requests. **What it showed that the tour doesn't:** for about a second, 20 requests were still routed to Java 1.0 while the Java 1.1 service was already answering, because the service is replaced just before the table changes. Its answers were only compared. So a box is named after what answered, and says so when that isn't what was asked for. **For slice 1:** the records are 18 MB, so the run kept in the repo must be cut down to its shapes and counts. A canary shares its other path with the shape before it (shapes 1 and 9), so counts must be split by who decided what, and when. Going from 10% to 50% gives no new shape, since only the share changes. |
| 1 | Built 20 December 2026. `./demo picture` draws your own run, or before any run the tour kept in `amorphic-demo-env/pictures/tour-2026-12-20.json` (8 KB, from 18 MB of records: `--keep` and `--from`). The run is cut at each decision that changed the routing (12 for the tour), and each period shows who answered and what share, what changed from the period before, and who decided, in the governor's words for an approval. A request goes to the latest period of its own table generation, so one that finishes just after a change counts where it ran. An approval that needs the app rebuilt is shown at the redeploy, with its own words. Each box is named after what answered, and counts the requests where that wasn't what was routed. `scripts/test_picture.py` (plain `unittest`, a greeter, run in CI) checks the counting, the cuts, the shares, the words and that a kept copy draws the same page. |
| 2 | Built 20 December 2026. The page has a second part, the account report, cut where the governor moved a recipe (the catalogue decisions for `account-value`): 3 periods in the tour. Each period draws a row of steps for the recipe that answered and, below it, dashed, for one run beside it, each step named with the version that answered it, and the calls a report took (11.5, from 4 to 19, against 3). A recipe run beside is its own request caused by the report, so it is counted apart and not as a report. The records say which steps ran, in order, but not which call was which step, so the tool reads one thing from the recipes in `catalogue.yaml` and `workshop.yaml`: which step sends one call for each holding (`each`), drawn as a stack. It reads only those lines, with no YAML library, and a run of the planner's recipe is matched to it by the plan's address. Reports that ran on a shape from before the routing moved (1 in the tour) are counted and not drawn. Two tests on a greeting card (written by hand, one greet per name, then the planner's) check the cuts, that a recipe beside is not a report, and the words. The kept tour is now 13 KB. |
| 3 | Built 20 December 2026. **Decided by the user:** the answer goes under each box, and the walk is plain Python. NetworkX is kept for a larger demo, where it will query the system's current state (for graphify), which is a different job from drawing a finished run. Under each box, for its period: what would have stopped if it had gone away then, quotes and account reports alike, since one instance can answer both. A request stops if it used that instance's answer; an answer only compared stops nothing (`stops`: the walk is request, then its steps, then who answered each). Quotes are counted as their period counts them, by the routing they ran on; the other outcome by time. Under a box: "if gone, stops:" and a line for each thing that would stop ("quotes", "some reports", or "nothing"); the shares are in "What each box is" ("If it went away, 25% of the quotes would stop."). A copy kept before the question is drawn as it was. The tour kept in `pictures/tour-2026-12-20.json` is now today's run with instances named by address (32,558 quotes in 12 periods, 18 KB). Two tests: what would stop, and one instance answering both outcomes. |
