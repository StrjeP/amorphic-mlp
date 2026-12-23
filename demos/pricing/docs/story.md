# The story: one call, many homes

This is the pricing demo told from start to end, with no commands to run. To do it yourself, follow the [step-by-step guide](guide.md). How it was built is in the [plan](../../../docs/history/amorphic-mlp-plan.md).

You have just taken charge of a system. An app quotes prices and values customers' accounts. The app is written in Java, but its prices come from a service: a separate program, written in Python, that the app asks over the network. It was built that way so other apps could use it too. The goal is one Java app: less to run and look after, and quicker, with no network call for each price. One rule is not negotiable: no customer may get a wrong price on the way, and that has to be shown by evidence, not hoped for. So nothing is switched over all at once. Every move is small and checked, and can be undone.

The app asks for what it wants, a quote or an account's value, and the system underneath works out the steps. The app's code never changes. What changes is where its requests for a price are sent, which is written in a small file called the address table. So which language does the pricing, and where it runs, can change while the app goes on running.

Changing it safely is the story. The part of the system called the **governor** reads the evidence and proposes each move, and you, the person in charge, approve it. Each decision is recorded with who made it and the evidence behind it, and the evidence from each step is what allows the next one.

Story 1 has two acts. In the first, Java proves it gives the same answers as Python and takes over from it. In the second, the Java pricing moves inside the app the same way, earning its place before the separate service is switched off. Story 2, the third act of the tour, starts where story 1 ends: the system finds a cheaper way to do one of its jobs, and proves it the same way before it serves anyone.

## Step 0: The starting point

Prices come from the Python service. It works, and it is trusted. Everything else is measured against it.

## Step 1: Shadow

This is where you take over. The team has a Java rewrite, version 1.0: the same version as Python's, because it is meant to behave the same. Nobody trusts it yet, so it serves no one. The app keeps returning Python's answer, but it also sends every request to Java in the background and compares the two results. This is called running in **shadow**.

Within minutes the comparison finds a problem. On amounts that land exactly on a half penny, Java rounds up and Python rounds to even. In one recorded run, 340 of 1,200 calls disagreed, and the last one was an ordinary amount: 732.98 GBP is exactly 916.225 USD, so Python said 916.22 and Java said 916.23. Java had passed its own build, because none of the agreed test cases hit this. Before a new version may answer anyone, it has to pass the **gate**: enough matching answers in a row, and none that differ. Java 1.0 doesn't pass. Without the shadow, this bug would have reached customers.

## Step 1b: Fix

The amount that caught the bug becomes a test, with Python's answer as the right one. It joins the set of cases that every version must get right, so that set learns from real requests. Java 1.0 fails the new test, which confirms that it describes the bug. Java's rounding is then corrected, and in Java 1.1 the test passes.

Java 1.1 is then compared in shadow, as 1.0 was. Thousands of answers now match in a row and the gate passes. The new test runs whenever Java is built, so the bug can't quietly return. Java has shown that it gives the same answers, but it hasn't served a real customer yet.

## Step 2: Canary

Java starts answering customers, first one call in ten and then half. A version that answers only a small share is called a **canary**, after the birds that miners took underground to warn them of gas. On those calls Python is still asked for its answer, so every answer Java gives is still checked. Python still answers everybody else. This step tests whether Java holds up with real customers, as well as whether its answers are correct.

## Step 3: Java answers everyone

The roles flip. Java answers every customer, which makes it the **serving** version, and Python becomes the shadow. The comparison keeps running in the other direction, which confirms that nothing broke in the handover. Python is now the one being checked.

## Step 3b: Python is switched off

With enough matching answers behind it, Python is switched off. Only Java is left. The pricing has moved from one language to another without the app's code changing at all.

## Step 4a: The module comes inside, as a shadow

The second act starts. The Java pricing was written as a **module**, a piece of code that can run as a service or inside the app. So the app is rebuilt and restarted with the module inside it. This is the one move that needs a restart, because a running app can't take in code it wasn't built with. The Java service still answers every customer. The module inside the app answers every call too, in the background, and the two are compared, exactly as Java was compared with Python in step 1.

It needn't stop the app at all. The rebuilt app could be treated as a new version and earn its place the same way, compared with the old one first and then answering a share, so that the old app goes on until the new one has proved itself. That isn't built yet.

## Step 4b: The module answers a share

The module inside the app starts serving, first 1 customer in 10 and then half, with the service still checking every answer it gives.

## Step 4c: The module answers everyone

The roles flip again. The module inside the app answers everyone, and the Java service checks it.

## Step 4: The service is switched off

With enough matching answers behind the module, the separate Java service is switched off. A question that once crossed the network to Python is now answered inside the app. There is one Java app, reached in small steps, and no customer got a wrong price on the way.

## Story 2: the account report makes too many calls

One Java app now, and a second look at the account report. It follows a **recipe**, a list of steps, which was written by hand. The recipe loads what the account holds, converts each holding that isn't already in the report's currency with a call of its own, and adds them up. The sample account holds three things, so that is four calls. The pension fund (`A-2002`) holds twenty, seventeen of them not in dollars, so valuing it takes nineteen. The cost grows with the account.

When the module came inside the app, the team added a batch converter beside it: one call converts a whole list, each amount converted and rounded on its own exactly as a single conversion would be, so the totals can't change. No recipe uses it. It is in the **catalogue**, the list of every step and version there is, and each entry there says what it needs and what it gives, which is called its **contract**.

Nobody rewrites the report. You ask the **planner** for an account's value. It works from the contracts in the catalogue and from what is running now, and finds a plan of three steps: load the holdings, convert them all in one batch, add them up. That is three calls, however many holdings an account has. Asked before act 2 it would have found no plan, because the batch converter only works inside the app.

The plan becomes a new recipe in the workshop, a private catalogue where new work is tried. No customer can be given its answer yet.

The governor proposes running it beside the recipe in use, and you approve. Every report is now valued twice: the customer gets the total they always got, and the planner's recipe runs in the background on the same request. The evidence counts whether the totals matched, and what each run cost in calls. In the recorded run, every one of the reports matched, and the planner's recipe made 3 calls a report where the old one made 11.5 on average across the two accounts. The governor would hold back a recipe whose totals differed, or one that made more calls, however well it matched. With enough matching totals behind it, the governor proposes putting it into use, you approve, and it values every account from then on. The decision record shows both approvals, with the evidence.

The time each run took is recorded too, but it isn't the measure here. Every call is inside the app, so it takes almost no time, and the planner's recipe runs in the background just after the customer's, so its time isn't a fair comparison. The call count is exact, and it is what would cost time and money if a step ran as a service.

## What ties it together

- **The app's code stays fixed, and where its requests go changes.** Each step is a different address table behind the same line of code.
- **Trust is earned in order.** Java's answers are only compared at first (shadow). Then it answers a share of customers (canary), then all of them (serving). Bringing it inside the app repeats the same order, and only then is the service switched off. Each step relies on evidence from the one before.
- **The planted bug is the point.** When step 1 fails, the demo is working. The process catches a small, plausible difference that code review would likely miss, and the fix comes with a test so the lesson stays learned.
- **The tooling follows the same rule.** The parts that watch over the system can move in the same way, between running inside the app and running as services. Only a person moves them.
- **A person decides and the evidence informs.** Nothing advances automatically. The governor proposes each move by written rules, and you approve every one. Each approval is recorded with who made it, why, and the evidence, which keeps responsibility visible.
- **After the move, the system improves itself.** A planner works out a recipe of its own from the contracts in the catalogue. The governor proposes comparing it and then putting it into use, each on your approval. It is worth using only if it gives the same results for less: in story 2, the same totals in 3 calls instead of one per holding.
