# Moving the Work: What the Pricing Demo Shows

![Five demos, each building on the others](../../../docs/articles/images/series/series-foundation.svg)

An app quotes prices to customers. The app is written in Java, but its prices come from a service: a separate program, written in Python, that the app asks over the network. This demo moves that work from Python to Java, and then inside the app itself, without a customer ever getting a wrong price and without the app's own code changing.

That is a small example of a larger idea. An amorphic system is one built to change its shape safely. A Python service, a Java service and code inside the app are three ways to do the same job, and each can be reviewed, replaced or brought closer. What makes that safe is evidence: each new version is shown to be right on real requests, one step at a time, before anybody depends on it.

What you will see:

- **One job, three homes.** The app asks for a price in the same way throughout. It never knows which version answered.
- **Each move is earned.** A new version is first asked in the background and only compared, which is called running in **shadow**. Then it answers a small share of customers, which is called being a **canary**. Then it answers everyone, and only then is the old one switched off. A rounding bug was planted on purpose, and it is caught before any customer sees it.
- **Almost nothing stops.** The app goes on running through every change but one: bringing the new code inside it needs a restart.
- **You decide.** The part of the system called the **governor** reads the evidence and proposes each move. A person approves it, and every decision is recorded with what it relied on.
- **A cheaper way, found by the system.** Each step says what it needs and what it gives, which is called its **contract**. A **planner** reads those and finds a cheaper way to value an account. That is compared with the old way before anybody is given its answer.

There are two stories. In the first you ask for the work to be moved, and in the second the system finds a better way to do some of it. To see them, run `./pricing-demo tour` and then `./pricing-demo tour shortcut` from the top of the repository. They take about eight minutes and two, and need Docker, curl and jq. The second demo, [Reshaping the pipeline](../../pipeline/docs/article.md), builds on this one: there the planner redraws a whole nightly report.

## Isomorphic, polymorphic, amorphic

At design time we usually pick a single shape: an application that calls a service. That shape stays fixed until someone decides to replace it. This is **isomorphic**.

Replacing the implementation behind that service is not a leap. A Java service takes over from a Python one, the routing changes, and the application never notices. The parts have changed, but the shape has not. This is **polymorphic**.

This demo takes one more step. Once the Java version has shown that it is correct, it comes inside the application, earning its place there the same way, and the separate service is switched off. The app asks the same question at the same address, but the shape is different. This is **amorphic**.

The demo has three goals, one after another. The first two make up the first story, and the third is the second story.

1. **Replace the Python service with a Java one, with no downtime and no wrong answers.** Java is checked against Python on live traffic before it serves anyone. It is caught disagreeing on a rounding edge case and isn't allowed further until it is fixed. Then it serves a share of customers, then everyone, and Python is retired. Every step only changes where the running app sends its requests. Nothing restarts, and every answer Java gives is compared with Python's until Python has gone.
2. **Bring the Java pricing into the app, for speed.** The pricing was written as a module, a piece of code that can run as a service or inside the app. The same steps again: the module inside the app is checked against the service, serves a share, then everyone, and the service is switched off. There is no call over the network any more, and one app to run. This is the one move that restarts the app.
3. **Reach the same result for less, with a plan that was devised, not designed.** The account report makes one pricing call for each holding. Nobody redesigns it. A planner reads the contracts in the catalogue, the list of every step and version there is, and works out a shorter path to the same answer: three calls, however many holdings. Its list of steps, called a **recipe**, is checked beside the one in use, and takes over only once every total has matched.

The third goal is where this is heading. The first two move code to where it runs best. The third changes how the work is done, from a goal and the contracts available, with no one drawing the new design. The planner is the part of this work with the most room to grow, and [Reshaping the pipeline](../../pipeline/docs/article.md) takes it further.

To go further, read [why each step works](deep-dive.md), do each one yourself with the [step-by-step guide](guide.md), or look something up in the [demo in detail](details.md). How it was built is in the [plan](../../../docs/history/amorphic-mlp-plan.md).

## Beyond the demo

The demo stops once the pricing is inside the app and one better recipe is in use, but the same moves keep going. Bringing code inside is called folding it in, and it can be folded out again. A version 2.0 could start as a service, and be compared with the 1.1 inside the app. When 2.0 proves itself, 1.1 is folded back out and 2.0 is folded in.

The shape also doesn't have to settle on a single location. If other applications later want the functionality, 2.0 can be offered as a service for them while staying inside the original app. The code then has locations, plural, co-existing under one address: one for performance, one for reuse.

We don't dictate the shape. Demand creates the shape.

## Storyboard

Each picture shows one step: what the app calls, which version answers customers, and which is only compared. Blue marks the one that answers, which is called **serving**. A dashed line marks one that is only compared, or gone. The first comparison is started by hand. From step 1b the governor proposes each move, and a person approves it: one step at a time in act 1, and most of act 2 at once.

The long names in the pictures, starting `pkg:`, are **addresses**. An address names one version of a job, such as version 1.1 of the pricing, written in Java.

### Story 1, act 1 · Replace Python with Java: no downtime, no wrong answers

#### Step 0 · The starting point

![Step 0: the app depends on one external Python service](images/stage-0-baseline.svg)

The app calls the Python service, and Python gives every answer.

#### Step 1 · Shadow (Java 1.0)

![Step 1: Java 1.0 is shadowed and caught disagreeing on rounding](images/stage-1-shadow.svg)

Callers still get Python's answer, while every call is also sent to Java and compared, and amounts that land on exactly half a penny show up the rounding bug: Python rounds a half to the even digit, and Java 1.0 always rounds it up.

#### Step 1b · Shadow (Java 1.1)

![Step 1b: Java 1.1 earns evidence in shadow](images/stage-1b-fix.svg)

The fix is a new address, `@1.1`, so its evidence starts from zero rather than inheriting the failure recorded against Java's `@1.0`. Python and Java share version numbers because they implement the same behaviour. Both did what version 1.0 of the specification asks, which never said what to do with half a penny, and still they disagreed. So a person says which answer is right, and that becomes version 1.1 of the specification, with a test. Python meets it without a change. Java 1.1 is the first Java version that does.

#### Step 2 · Canary

![Step 2: Java serves a growing share while Python keeps checking it](images/stage-2-canary.svg)

Java now answers a share of the calls, one in ten and then half. Every answer it gives is still compared with Python's, so trust is extended in steps.

#### Steps 3 and 3b · Java answers everyone, then Python is switched off

![Step 3b: Java takes over and Python is scaled to zero](images/stage-3-deprecate.svg)

Java answers everyone, with Python still asked in shadow to check it, and then Python is stopped. The app has not been restarted once. Most migrations stop here.

### Story 1, act 2 · Bring Java into the app: speed

#### Step 4a · The module comes inside, as a shadow

![Step 4a: the module is inside the app as a shadow, and the Java service still serves](images/stage-4a-inside-shadow.svg)

The app is rebuilt and restarted with the Java pricing inside it. This is the one move that needs a restart. The service still serves every customer, and the module inside answers every call in the background to be compared, as Java was against Python in step 1.

#### Steps 4b and 4c · Canary, then serving

The module inside the app serves a share of customers, first one in ten and then half, with the service checking every answer it gives. Then the roles flip: the module serves everyone, and the service checks it. This time one approval covers all three steps. The governor makes each one when its evidence is in, and a single answer that differed would end the approval.

#### Step 4 · The service is switched off

![Step 4: folded in, same address, new shape](images/stage-4-fold-in.svg)

With enough matching answers behind the module, the Java service is switched off. The app still asks the same question at the same address, but nothing crosses the network: asking for a price is now an ordinary call from one part of the program to another.

### Story 2 · A shorter path, devised not designed: cost

#### The loop and the batch

![The loop and the batch: the same total, a different cost](images/act-3-loop-versus-batch.svg)

The account report's recipe was written by hand. It loads what the account holds, converts each holding that isn't in the report's currency with a call of its own, and adds them up. A pension fund with twenty holdings, seventeen of them not in dollars, takes nineteen calls, and the cost grows with the account. When the module came inside, the team also added a batch converter: one call converts a whole list, each amount rounded exactly as a single call would, so no total can change. No recipe uses it.

#### Devised: the planner finds the path

![Devised, not designed: the planner chains contracts from what it has to what is wanted](images/act-3-devised.svg)

Nobody rewrites the report. The planner is given the goal, an account's value in one currency, and works from two things: the contracts in the catalogue, and the **inventory**, which says what is running. It searches for the fewest steps from what it has to what is wanted, and finds three: load the positions, batch-convert them, add them up. The sum needs amounts that are `rounded-half-even`, the rule that Java 1.0 broke, and the batch converter's contract says that it follows it. The single convert step can't be used here, because it works on one amount and the sum needs a list. Asked before the module came inside, the planner said there was no plan, and that the batch converter would make one if it were running.

The plan becomes a recipe in the workshop, a private catalogue where new work is tried. No customer can be given its answer yet.

#### Compared, then put into use

![Story 2: the planner's recipe runs beside the published one](images/act-3-recipe-shadow.svg)

The governor proposes running the planner's recipe beside the published one, which is the one in use. Every report is valued twice: the customer gets the published total, and the evidence counts whether the planner's total matched and how many calls each made. In the recorded tour, all 186 reports matched, at 3 calls a report against 11.5 on average. The governor would hold a recipe whose totals differed, or one that made more calls, however well it matched. With enough matching totals, it proposes publishing the recipe, and from then on it values every account.

These three aren't built.

### Beyond 1 · 2.0 compared with the 1.1 inside the app

![Beyond 1: 2.0 is shadowed against the folded-in 1.1](images/beyond-1-v3-shadowed.svg)

The moves repeat with the roles reversed: the 1.1 inside the app is now the one to match, and 2.0 earns its evidence as a separate service.

### Beyond 2 · 2.0 folded in, 1.1 folded back out

![Beyond 2: 2.0 is folded in and 1.1 is folded back out](images/beyond-2-swap.svg)

The newcomer joins the app and the older version leaves it, mirroring the original move.

Open question: once 1.1 is folded out, what calls it (other consumers, a fallback, a shadow for 2.0), or is it simply retired?

### Beyond 3 · 2.0 in two locations

![Beyond 3: one address, two locations](images/beyond-3-two-locations.svg)

The same address leads inside the original app, and to a separate service for everyone else, so the locations co-exist rather than replace each other.

## Closing

The demo is the first turn of a larger loop, with a person approving every move: new versions let in step by step as the evidence allows, contracts that hold wherever the code runs, and a governor that reshapes the system to meet demand. That argument is written up in [The Governor: Letting Evidence Reshape a System](../../../docs/articles/the-governor.md).

Four more demos follow this one: [Reshaping the pipeline](../../pipeline/docs/article.md), [Judging the answer](../../agent/docs/article.md), [Making room](../../capacity/docs/article.md) and [Patched by Friday](../../forced-change/docs/article.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude. I find it a welcome way to accelerate things.
