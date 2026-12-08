# The story: one call, many homes

This is the high-level account of how the demo's stages connect. For the build detail and what is done so far, see [amorphic-mlp-plan.md](amorphic-mlp-plan.md). To run it yourself, follow the [step-by-step guide](guide.md).

You have just taken charge of a system. An app quotes prices and values customers' accounts. Its pricing runs in a separate Python web service, built that way so other systems could reuse it. The goal is one Java app: less to run and maintain, fewer network calls, less time and CPU spent per quote. One rule is not negotiable: no customer may get a wrong price on the way, and that has to be shown by evidence, not promised. And there is no big-bang release: every move is small, checked, and can be undone.

The app asks for what it wants, a quote or an account's value, and the platform works out the steps. That code never changes. What changes is where the pricing calls go, decided by a small address table. The system's shape is fluid: which language does the pricing and where it runs can change while it runs, with no restart. Changing it safely is the story: a governor proposes each move from the evidence, and you, the person in charge, approve it. Each decision is recorded with who made it and the evidence behind it (`./demo decisions`), and evidence from each step is what allows the next one.

The story has two acts. In the first, Java proves it gives the same answers as Python and takes over from it. In the second, the Java module moves inside the app the same way, earning its place before the separate service is retired.

## Stage 0: Baseline

Pricing is done by a Python service. It works, it is trusted, and the app calls it over HTTP. This is the starting point everything else is measured against.

## Stage 1: Shadow

This is where you take over. The team has a Java rewrite (v2.0). Nobody trusts it yet, so it serves no one. The app keeps returning Python's answer, but it also sends every request to Java in the background and compares the two results.

Within minutes the comparison finds a problem. On amounts that land exactly on a half penny, Java rounds up and Python rounds to even. In the recorded run, 340 of 1,200 calls disagreed, and the last one was an ordinary amount: 732.98 GBP is exactly 916.225 USD, so Python said 916.22 and Java said 916.23. Java had passed its own build, because none of the agreed test cases hit this. The gate script reads the evidence and refuses to pass. Without the shadow, this bug would have reached customers.

## Stage 1b: Fix

The mismatch the shadow caught, recorded in `/evidence`, is turned into a regression test: the same input, with Python's answer as the expected result. The same case is added to the shared golden test set, so the contract itself learns from live traffic. Run against v2.0, the test fails, which confirms it describes the bug. Java's rounding is then corrected, and in v2.1 the test passes.

v2.1 goes back into the shadow slot. Thousands of answers now match in a row and the gate passes. The evidence that found the bug is now part of the build, so the bug can't quietly return. Java has proven it gives the same answers, but it hasn't served a real customer yet.

## Stage 2: Canary

Java starts serving real traffic, first 10% of calls and then half. On those calls Python is still asked for its answer, so every answer Java gives is still checked. Python remains the champion and stays available as the fallback. This stage tests whether Java holds up under real traffic, not just whether its answers are correct.

## Stage 3: Promote

The roles flip. Java becomes the champion and Python becomes the shadow. The comparison keeps running in the other direction, which confirms that nothing broke in the handover. Python is now the one being checked.

## Stage 3b: Deprecate

With enough matched evidence behind it, Python is switched off. Java is the only implementation. The capability has moved languages without the app's code changing at all.

## Stage 4a: The module comes inside, as a shadow

The second act starts. The Java logic was built as a plain library, so the app is redeployed with that library inside it. This is the one move that needs a redeploy, because a running app can't load code it wasn't built with, so the governor says so and `./demo approve` does both. The Java service still serves every customer. The module inside the app answers every call too, in the background, and the two are compared, exactly as Java was compared with Python in stage 1.

That redeploy is the one place the story still stops and starts the app. It needn't. The redeployed app could be treated as a new version of the app and earn its place the same way, shadowed and then canaried against the old one, so the old app serves until the new one has proved itself. Loading the module into the running app (OSGi-style) would avoid the restart, but would put unchecked code into the process serving customers. Neither is built yet.

## Stage 4b: The module answers a share

The module inside the app starts serving, first 1 customer in 10 and then half, with the service still checking every answer it gives.

## Stage 4c: The module is the champion

The roles flip again. The module inside the app serves everyone, and the Java service checks it.

## Stage 4: The service is retired

With enough matched evidence behind it, the separate Java service is stopped. The call that once crossed the network to Python is now an ordinary method call inside the app, and the evidence shows the `local` binding. One Java app, no pricing calls over the network: a modulith, reached without a big-bang release.

## What ties it together

- **The call site stays fixed and the address moves.** Each stage is a different address table behind the same line of code.
- **Trust is earned in order.** Java's answers are compared before they are served (shadow), then Java serves a share of traffic (canary), then all of it (champion). Bringing it in-process repeats the same order: shadow, canary, champion, and only then is the service retired. Each step relies on evidence from the one before.
- **The planted bug is the point.** When stage 1 fails, the demo is working. The process catches a small, plausible difference that code review would likely miss, and the fix comes with a test so the lesson stays learned.
- **The tooling follows the same rule.** The inventory and governor have addresses in the same table, so they too can run in-process or as services without their callers changing. Only a person moves them.
- **A person decides and the evidence informs.** Nothing advances automatically. By hand, you read the gate's result and edit the table. With the governor, the rules propose each move from the evidence, and you still approve every one, and each approval is recorded with who made it, why, and the evidence, which keeps responsibility visible.
- **After the move, the system improves itself.** Once it is one Java app, a planner can work out a recipe of its own for an outcome, add it to a private workshop catalogue, and the governor proposes running it in shadow and then publishing it, each on your approval (the demo README, "The catalogue"). What makes such a recipe worth publishing (for now it does the same work) comes next.
