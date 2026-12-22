# Moving the Work: What the Pricing Demo Shows

![Five demos, each building on the others](images/pipeline/series-foundation.svg)

Amorphic systems are built to change shape safely, and this demo shows the foundation: a pricing capability moves from a Python service to a Java service and then into the app that calls it, and each move is proved correct on live traffic before it serves anyone. Programming languages, web services and code inside the app are all ways to realise the same capability, and each is available to be reviewed, replaced or brought closer. The key is evidenced change: correctness proved in the live environment, one step at a time.

The capabilities it shows:

- **One address, many implementations.** Python, Java as a service, and Java inside the app all realise the same capability, so the caller never changes.
- **Evidenced change.** Each move goes shadow, canary, promote, retire. Every answer served is compared with the incumbent's, and a planted rounding bug is caught in shadow before any customer sees it.
- **Changes applied live.** Routing changes apply to the running app with no restart; bringing the module inside is the one move that redeploys.
- **Governed.** A governor proposes each move from the evidence, a person approves it, and every decision is recorded with what it relied on.
- **A cheaper path, found.** The planner finds a cheaper way to value an account from the contracts in the catalogue, and its recipe is proved beside the published one before it serves.
- **The tooling moves too.** The catalogue, inventory and governor run in-process or as their own services.

To see it, run `./pricing-demo tour` from the top of the repository (about ten minutes; Docker, curl and jq). The second demo, [Reshaping the pipeline](reshaping-the-pipeline.md), builds on this one: there the planner goes from finding one recipe to drawing a whole pipeline.

## Isomorphic, polymorphic, amorphic

At design time we usually pick a single shape: an application that calls a service. That shape stays fixed until someone decides to replace it. This is **isomorphic**.

Replacing the implementation behind that service is not a leap. A Java service takes over from a Python one, the routing changes, and the application never notices. The parts have changed, but the shape has not. This is **polymorphic**.

This demo takes one more step. Once the Java module has evidenced that it is correct, it comes inside the application, earning its place there the same way, and the remote service is retired. The call site is the same and the address is the same, but the shape is different. This is **amorphic**.

The demo tells this as three goals, one after another. Each is reached in small steps, a governor proposes each step from the evidence, and a person approves it. `./pricing-demo tour` runs all three.

1. **Replace the Python service with a Java one, with no downtime and no wrong answers.** Java is checked against Python on live traffic before it serves anyone. It is caught disagreeing on a rounding edge case and isn't allowed further until it is fixed. Then it serves a share of customers, then everyone, and Python is retired. Every step is a change to the running app's routing. Nothing restarts, and every answer Java gives is compared with Python's until Python has gone.
2. **Fold the Java service into the app, for performance.** The same steps again: the module inside the app is checked against the service, serves a share, then everyone, and the service is retired. The network hop goes, and there is one app to run. This is the one move that redeploys the app.
3. **Reach the same result for less, with a plan that was devised, not designed.** The account report makes one pricing call for each holding. Nobody redesigns it. A planner reads the contracts in the catalogue, what each step needs and gives, and works out a shorter path to the same answer: three calls, however many holdings. Its recipe is checked beside the published one on live traffic, and is published only once every total has matched.

The third goal is where this is heading. The first two move code to where it runs best. The third changes how the work is done, from a goal and the contracts available, with no one drawing the new design. The planner is the part of this work with the most room to grow, and [Reshaping the pipeline](reshaping-the-pipeline.md) takes it further.

For the build itself, see the [plan](../history/amorphic-mlp-plan.md), the [story of the steps](../story.md), the [step-by-step guide](../guide.md) and the [demo walkthrough](../../amorphic-demo-env/README.md).

## Beyond the demo

The demo stops at one fold-in and one better recipe, but the same moves keep going. A 2.0 can be deployed as a service and shadowed against the folded-in 1.1. When 2.0 proves itself, 1.1 is folded back out and 2.0 is folded in.

The shape also doesn't have to settle on a single location. If other applications later want the functionality, 2.0 can be offered as a REST service for them while staying folded in locally for the original app. The code then has locations, plural, co-existing under one address: one for performance, one for reuse.

We don't dictate the shape. Demand creates the shape.

## Storyboard

Each panel shows one step: what the app calls, which address serves the answer, and what is only compared. Blue marks what serves. Dashed marks what is shadowed or gone. A governor proposes each move from step 1b onwards, and a person approves it.

### Act 1 · Replace Python with Java: no downtime, no wrong answers

#### Step 0 · Baseline

![Step 0: the app depends on one external Python service](images/storyboard/stage-0-baseline.svg)

The app calls one remote address, and Python serves every answer.

#### Step 1 · Shadow (Java 1.0)

![Step 1: Java 1.0 is shadowed and caught disagreeing on rounding](images/storyboard/stage-1-shadow.svg)

Callers still get Python's answer, while every call is also sent to Java and compared, and the half-penny cases expose the rounding bug.

#### Step 1b · Shadow (Java 1.1)

![Step 1b: Java 1.1 earns evidence in shadow](images/storyboard/stage-1b-fix.svg)

The fix is a new address, `@1.1`, so its evidence starts from zero rather than inheriting the failure recorded against Java's `@1.0`. Python and Java share version numbers because they implement the same behaviour: the bug is two implementations of 1.0 disagreeing.

#### Step 2 · Canary

![Step 2: Java serves a growing share while Python keeps checking it](images/storyboard/stage-2-canary.svg)

The direction of serving flips for a share of calls, but every answer Java serves is still compared with Python's, so trust is extended in steps.

#### Steps 3 and 3b · Promote, then deprecate Python

![Step 3b: Java takes over and Python is scaled to zero](images/storyboard/stage-3-deprecate.svg)

Java becomes the serving version with Python as its shadow, and then Python is stopped. Deprecation is a routing change followed by a scaling change, and the app is not redeployed. Most migrations stop here.

### Act 2 · Fold Java into the app: performance

#### Step 4a · The module comes inside, as a shadow

![Step 4a: the module is inside the app as a shadow, and the Java service still serves](images/storyboard/stage-4a-inside-shadow.svg)

The Java pricing was built as a plain library, so the app is redeployed with it inside. This is the one move that needs a redeploy. The service still serves every customer, and the module inside answers every call in the background to be compared, as Java was against Python in step 1.

#### Steps 4b and 4c · Canary, then serving

The module inside the app serves a share of customers, first one in ten and then half, with the service checking every answer it gives. Then the roles flip: the module serves everyone, and the service checks it.

#### Step 4 · Fold-in

![Step 4: folded in, same address, new shape](images/storyboard/stage-4-fold-in.svg)

With enough matched evidence behind the module, the Java service is retired. The call site and address are unchanged, but the binding is now local and the network hop has gone: a pricing call is now an ordinary method call.

### Act 3 · A shorter path, devised not designed: cost

#### The loop and the batch

![The loop and the batch: the same total, a different cost](images/storyboard/act-3-loop-versus-batch.svg)

The account report's recipe was written by hand. It loads what the account holds, converts each holding that isn't in the report's currency with a call of its own, and adds them up. A pension fund with twenty holdings, seventeen of them not in dollars, takes nineteen calls, and the cost grows with the account. When the module came inside, the team also added a batch converter: one call converts a whole list, each amount rounded exactly as a single call would, so no total can change. No recipe uses it.

#### Devised: the planner finds the path

![Devised, not designed: the planner chains contracts from what it has to what is wanted](images/storyboard/act-3-devised.svg)

Nobody rewrites the report. The planner is given the goal, an account's value in one currency, and works from two things: the contracts in the catalogue, which say what each step needs and gives, and what the inventory says is running. It searches for the fewest steps from what it has to what is wanted, and finds three: load the positions, batch-convert them, add them up. The single convert step can't be used here, because it works on one amount and the sum needs a list. Asked before the module came inside, the planner said there was no plan, and that the batch converter would make one if it were running.

The plan becomes a recipe in a private workshop catalogue, where no customer can be served by it.

#### Proved in shadow, then published

![Act 3: the planner's recipe runs beside the published one](images/storyboard/act-3-recipe-shadow.svg)

The governor proposes running the planner's recipe beside the published one. Every report is valued twice: the customer gets the published total, and the evidence counts whether the planner's total matched and how many calls each made. In the recorded tour, all 186 reports matched, at 3 calls a report against 11.5 on average. The governor would hold a recipe whose totals differed, or one that made more calls, however well it matched. With enough matching totals, it proposes publishing the recipe, and from then on it values every account.

### Beyond 1 · 2.0 shadowed against the folded-in 1.1

![Beyond 1: 2.0 is shadowed against the folded-in 1.1](images/storyboard/beyond-1-v3-shadowed.svg)

The moves repeat with the roles reversed: the in-process 1.1 is now the incumbent, and 2.0 earns its evidence as a remote service.

### Beyond 2 · 2.0 folded in, 1.1 folded back out

![Beyond 2: 2.0 is folded in and 1.1 is folded back out](images/storyboard/beyond-2-swap.svg)

The challenger joins the app and the incumbent leaves it, mirroring the original move.

Open question: once 1.1 is folded out, what calls it (other consumers, a fallback, a shadow for 2.0), or is it simply retired?

### Beyond 3 · 2.0 in two locations

![Beyond 3: one address, two locations](images/storyboard/beyond-3-two-locations.svg)

The same address is bound locally for the original app and remotely for everyone else, so the locations co-exist rather than replace each other.

## Closing

The demo is the first turn of a larger loop, with a person approving every move: evidence-gated progressive delivery, contracts that presume remote, and a governor that reshapes the system to meet demand. That argument is written up in [The Governor: Letting Evidence Reshape a System](the-governor.md).

Three more demos follow this one: [Reshaping the pipeline](reshaping-the-pipeline.md), [Judging the answer](judging-the-answer.md) and [Making room](making-room.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude. I find it a welcome way to accelerate things.
