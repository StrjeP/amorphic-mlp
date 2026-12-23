# The Concierge: Plan

**Status: agreed, 23 December 2026.** Both steps are built. This is the rest of [spec 07](specs/07-the-concierge.md); the first part, [the inventory](inventory-bindings-plan.md), is finished.

## Intention

Today a program that wants a price gets whichever version the address table says. It can't ask for the Java one, or for the old one, even while both are running.

Afterwards it can. It says what it needs, and the Concierge answers with directions: which running version to use, where it is, and why that one. Or it says no, and gives the reason for each version it ruled out. The caller then makes the call itself.

Nothing changes for a caller that doesn't ask. `/quote` still goes where the table says.

## What is there already

Read from the code, 23 December 2026:

- **An address can say what is wanted.** `pkg:amorphic/pricing-calc?lang=java` is any Java version, and `Address.matches` compares it with a real one.
- **The inventory knows what is really running,** and since when, and why something stopped.
- **The catalogue knows how each version is called.** Java takes the common envelope. Python doesn't, so it is reached through an adapter. The app already has the code for both.
- **The resolver chooses the highest version.** It gives one sentence for a refusal, and not a reason for each version. It knows nothing about what is running, or on trial.
- **Every address table that was put into use is on record,** with the decisions.

## The steps

Each is a pull request of its own.

| | Step | Done when |
|---|---|---|
| 1 | **Choosing.** `:concierge`, a new part of the framework: a request in, directions out, or a no. Each answer is recorded: who asked, for what, and where they were sent. It has a short page, with the kitchen as its example | Each rule in spec 07, section 4, has a test. Every version that wasn't chosen comes with one reason. **Done, 23 December 2026:** `:concierge`. |
| 2 | **Asking, in the pricing demo.** `./pricing-demo ask python 100` shows the directions, then the price | The table below comes out as written, in the running demo. **Done, 23 December 2026:** it does, at every step |

## What the demo should answer

| At step | Asked for any | Asked for Python | Asked for Java |
|---|---|---|---|
| 0 | Python 1.0 | Python 1.0 | No: none is running |
| 1b | Python 1.0 | Python 1.0 | No: 1.1 is on trial, and 1.0 is withdrawn |
| 2 | Python 1.0 | Python 1.0 | No: 1.1 is on trial |
| 3 | Java 1.1 | **Python 1.0** | Java 1.1 |
| 3b | Java 1.1 | No: it was stopped on purpose | Java 1.1 |
| 4 | Java 1.1, inside the app | No: it was stopped on purpose | Java 1.1, inside the app |

Step 3 is the one worth showing. Java serves everybody, and a caller that still needs Python can have it, for as long as it runs.

## What changes for a reader

- **The tour stays the same,** and so does everything the other commands print.
- **The demo gets one more command,** in its help and in `DETAILS.md`. The guide gets a short experiment in Part 4.
- **The framework gets one more part,** in its table and with a page of its own.

## Things to watch

- **One version can be in two places.** At step 4a, Java 1.1 serves as a service while the same version inside the app is on trial. So what is on trial is a version *at a place*, and the directions lead to the place that serves.
- **A new version runs for a moment before the table mentions it.** It is then neither serving nor on trial, and nobody has approved it. Step 1 found this, and doesn't offer it: only what serves, or has served before, is offered.
- **Asking may be slow when something is down.** The inventory looks afresh for each question. That takes milliseconds when everything answers, and up to two seconds when something doesn't.
- **The inventory not being ready is no reason to refuse.** Being ready is about whether there is enough evidence to move work. A version that answers as itself can be used.
- **These calls add nothing to the evidence.** The governor doesn't see them, as spec 07 says. The command says so too.

## Decisions

23 December 2026, with the user:

- **A version is on trial until it has once been the serving one.** The spec first said "on trial" of any version that the table has only as a shadow or a canary. At step 3 that included Python, which is there only to check Java's answers, though it had served everybody the day before. The record of decisions shows what has served. One that served and turned out to be faulty is still offered until somebody withdraws it in the catalogue. That is what withdrawing is for.
- **In the demo, the app plays the caller.** The directions give an address such as `http://py-pricing:8000`, which works only between the containers, and at step 4 there is no address at all, because Java is inside the app. So the app asks the Concierge, reads the directions, and calls that version with the code it already has. The Concierge still doesn't carry the call.
- **If the version has gone by the time of the call, the app asks again once.** It checks that who answered is who it was sent to. If the second try fails too, it says so.
- **For the demo, the command takes plain words:** `./pricing-demo ask python|java|any [version] <amount>`. It shows the address it made from them. In the system itself, a request is always an address with its qualifiers.

## For later

Two directions from the user, 23 December 2026. Neither is built here, but the first steps mustn't make them harder.

**Where something is, as a qualifier.** The catalogue would say where each thing is, in the same way as it says which language it is written in. A caller could then ask for a place, and the inventory could easily find the *nearest* one that is running. One thing to settle then: the same version may run in several places, and today a version's qualifiers are part of its name.

**An answer made of several parts.** A real request would ask for more than a language: "a price, from a REST service written in Java". There may be no single thing that is all of that. The system could then propose a combination that is, such as a Java version with something in front of it that speaks REST. How it would do so is still to be talked through. The planner already puts steps together to reach a result, so it is the likely place to start.

So a no from the Concierge says which part of the request each version failed on. That is what a later step would need, to know what is missing.

**Not in this plan:** other ways to choose (nearest, cheapest, quickest), a Concierge that runs as a service of its own, using it for the steps of a recipe, and a command that shows who has been relying on an old version. The record for that last one is kept from step 1.
