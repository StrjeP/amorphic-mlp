# The series and the code: what is shown so far

A comparison of the fourteen articles in the [Amorphic Systems series](https://medium.com/@stephen.james.price/amorphic-systems-a-map-of-the-series-and-why-its-one-idea-not-fourteen-5aad6932a998) with what this repository builds, as of 19 December 2026.

The project demonstrates most of the core ideas. The thinnest areas are trust (signing and governance) and behaviour over time.

## How to read it

The articles compared are the text as published on 22 November 2026. The article on the Composer was compared from its 17 November restyle draft and may differ a little from what is live.

- **Shown** means the idea runs in at least one demo.
- **Mostly** means the main idea runs and a named part is missing.
- **Partly** means a narrower form runs.

"Missing" rests on searches of the code and the specs, including each spec's own list of what it leaves out. It is not a line-by-line review.

## At a glance

| Article | State |
|---|---|
| 1. Amorphic Systems | Shown |
| 2. Managing the Assets | Shown |
| 3. Topologies | Shown |
| 4. Metadata | Mostly |
| 5. Consistent Addressing | Mostly |
| 6. The Composer | Partly |
| 7. Uniform Access | Partly |
| 8. The Envelope | Mostly |
| 9. Outcome to Expectation | Partly |
| 10. Amortising a Graph of Demands | Partly |
| 11. Providence | Partly |
| 12. MRP II | Partly |
| 13. Building a Reusable Toolset | Partly |
| 14. Governance | Partly, and the least so |

## Article by article

### 1. Amorphic Systems

**Shown.** An outcome is asked for by name and the system works out how to meet it, then changes that as evidence arrives.

- The composer runs an outcome's recipe ([spec 04](specs/04-composition.md)), and the planner devises one from each step's contract ([planner plan](history/planner-plan.md)).
- The demos move work between services, fold it into the app, and split or join steps ([walkthrough](../demos/pricing/docs/guide.md), [data pipeline](../demos/pipeline/docs/guide.md)).

### 2. Managing the Assets

**Shown.** What could run and what is running are kept apart and read together.

- [Catalogue](../amorphic-systems/catalogue) ([spec 05](specs/05-catalogue.md)) and [inventory](../amorphic-systems/inventory-core), joined by address.
- Several catalogues link to each other without being merged.

### 3. Topologies

**Shown.** Each run records the shape it actually had.

- [Topology](../amorphic-systems/topology) ([spec 03](specs/03-topology.md)): addressed by a hash of its content, in a log that is only appended to. A topology is not signed.

### 4. Metadata

**Mostly.** The catalogue's entries are made of versioned aspects, and the definitions of those aspects are catalogue entries that describe themselves ([spec 05](specs/05-catalogue.md)).

- **Missing: lenses.** A new major version of a definition is refused until they exist, and specs 01, 02 and 05 leave them out.

### 5. Consistent Addressing

**Mostly.** Addresses are PURLs with versions and ranges, resolved by one resolver ([spec 01](specs/01-consistent-addressing.md), [addressing](../amorphic-systems/addressing)).

- "Who is affected?" is answered by the [forced change demo](../demos/forced-change/docs/guide.md): a notice finds the builds that contain an affected library version, and the way in.
- **Missing: an ordering of qualifiers, "nearness" between candidates, and type definitions.** Spec 01 takes the highest matching version and no other preference.

### 6. The Composer

**Partly.** A recipe is a graph, run wave by wave, and which recipe a caller gets can depend on who is asking.

- **Missing: a signed plan, a redirect, and options handed back to the caller.** Spec 04 leaves out redirecting a request.
- The names differ. See [where the two disagree](#where-the-two-disagree).

### 7. Uniform Access

**Partly.** One request shape reaches a step whether it is local, remote or behind an adapter ([spec 02](specs/02-envelope-and-uniform-access.md), [access](../amorphic-systems/access)).

- **Missing: a handover from stored data to a live stream, one piece of logic run as both batch and stream, and the fuller request of context and activity.** Spec 02 leaves out streams and the wider request model.

### 8. The Envelope

**Mostly.** A header plus named aspects, each with its own schema, and every request and reply carries what caused it ([envelope](../amorphic-systems/envelope)). Quality facts travel as an aspect.

- **Missing: an integrity aspect, lenses, nesting, and other transports.** JSON over HTTP, or in-process.

### 9. Outcome to Expectation

**Partly.** An outcome can carry what counts as good, a time to chase and a time to give up, and what to do either way ([expectation](../amorphic-systems/expectation), [data pipeline](history/data-pipeline-demo-plan.md)). Something not arriving is a state of its own.

- **Missing: deadlines that flow backward to the sources, expectations that are revised, and choreography.**

### 10. Amortising a Graph of Demands

**Partly.** The graph is walked forward to see impact: a recipe is replaced only once every team owning one of its steps approves. Steps that can share a pass over the data are joined ([planner](../amorphic-systems/planner)).

- **Missing: attaching a new demand to work already running, and reusing its results.** Spec 04 leaves both out. A recipe on trial runs all of its steps again, beside the one serving.

### 11. Providence

**Partly.** Steps check what they claim and the facts travel with the data. Retention rules know which data can be made again from what is kept, so the rest can be deleted, which is the article's storage saving ([capacity demo](history/capacity-demo-plan.md)).

- **Missing: signatures on evidence, and a record of why one value won over another.**

### 12. MRP II

**Partly.** The planner weighs routes by their cost, and the capacity demo forecasts a shortage before it happens ([measure](../amorphic-systems/measure)).

- **Missing: yield, the value of what an outcome unlocks, the latest safe time to start, and batching of demands.**

### 13. Building a Reusable Toolset

**Partly.** Aspects are checked against JSON Schema, changes are only ever added, and a person approves the ones that matter.

- **Missing: a document store with an indexed table beside it.** The stores are files.

### 14. Governance

**Partly.** What a model may be sent needs a signature on record ([agent demo](history/agent-pipeline-demo-plan.md)), and how long data is kept is a rule on the data. Every use of an AI-written change can be run again and compared with the build it gave ([forced change demo](../demos/forced-change/docs/guide.md), step 8), though those records are not signed.

- **Missing: a resource that decides for itself whether to take part, with deny as the default.**

## Where the two disagree

- **Composer.** In article 6 it works out how, and something else delivers. In the code the `composer` runs the steps, and the `planner` does most of what the article calls composing.
- **Deny by default.** Article 14 says a caller with no applicable policy gets nothing. In the code, an entry that states no visibility is open to everyone ([Visibility](../amorphic-systems/addressing/src/main/java/dev/amorphic/addressing/Visibility.java)). This was chosen so that older content resolves as it always did.

## What could come next

- **Signing** recurs across articles 6, 8, 11 and 14, and in the specs' own lists of what is left out. It would make a small, clear next demo.
- **A consumer setting its own bar.** Today the evidence needed is set per outcome, and a team can approve or withhold. Letting each consumer say how much evidence it needs before it accepts a change is not built.
- **Lenses** are named in three specs and block a second major version of any catalogue definition.
