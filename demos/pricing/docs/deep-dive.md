# Deep dive: why each step works

[The demo's page](../README.md) tells its two stories in short. `./pricing-demo tour` shows the first happening, and `./pricing-demo tour shortcut` the second. This page takes the same steps and explains each one: why it is there, what is checked, and what it is called in the code and the other documents. There is nothing to run.

The starting point is an app, written in Java, that quotes prices and values customers' accounts. Its prices come from a service: a separate program, written in Python, that the app asks over the network. It is separate because the pricing was already written in Python. The goal of the first story is one Java app: less to run and look after, and no network call for each price.

One rule holds throughout. No customer may get a wrong price on the way, and that has to be shown by evidence, not hoped for. So nothing is switched over all at once. Every move is small and checked, and can be undone.

## How the app stays the same

The app asks for what it wants, a quote or an account's value, and the system underneath works out the steps. Where its requests for a price are sent is written in a small file called the **address table**. Every step below is a different address table behind the same line of code. So which language does the pricing, and where it runs, can change while the app goes on running.

## Who proposes, and who decides

The part of the system that proposes each move is called the **governor**. It reads the evidence, which is what the comparisons found, and follows [written rules](../run/governor-rules.yaml). It can't approve its own proposals: you do, and each decision is recorded with who made it, why, and the evidence it rested on.

These are the rules' limits. A single answer that differs stops everything until somebody understands why.

| Before the new version may… | It needs |
|---|---|
| answer 1 customer in 10 | 1,000 matching answers in a row |
| answer half | 100 more, given to customers and checked |
| answer everyone | 1,000 in a row |
| be left on its own, with the old one switched off | 1,000 in a row |
| (for a new recipe) be used for every account | 100 matching totals, and no more calls than the old one |

Each count starts again after every move. Before any of them, the new version has to pass every test of the newest version of the specification.

It knows what you are working towards because you told it. Your words, "The pricing should be in Java", are recorded at the start, and each proposal on the way quotes them. They count as no evidence and approve nothing. Without them the system would see no reason to move: a version written in Java isn't better for that alone.

You can approve one change, or a **whole move** at once. A whole move is a version taking over: a few customers, then half, then everyone. Approving it changes who is asked, and not what is checked. The governor makes each step itself, and only when that step has the evidence in the table. In the first tour, you approve act 1 a step at a time, and act 2 as a whole.

Your approval is for that version, in that place, by the rules as they were when you were shown them. It is over when the move is finished. It also ends early, and you are asked again, if:

- one answer differs
- somebody withdraws the version
- the rules are edited
- anybody changes where requests go in some other way
- you take it back, with `take-back`

It stops there, and doesn't go back. If a version that answers half the customers starts to disagree, it goes on answering half until a person moves them. Going back is still your decision.

## Story 1, act 1: from Python to Java

### Step 0: The starting point

Prices come from the Python service. It works, and it is trusted. Everything else is measured against it.

### Step 1: Shadow

The team has a Java rewrite, version 1.0: the same version as Python's, because it is meant to behave the same. Nobody trusts it yet, so it serves no one. The app keeps returning Python's answer, but it also sends every request to Java in the background and compares the two results. This is called running in **shadow**.

Within minutes the comparison finds a problem. On amounts that land exactly on a half penny, Java 1.0 always rounds up, and Python rounds to the even digit. In one recorded run, 340 of 1,200 calls disagreed, and the last one was an ordinary amount: 732.98 GBP is exactly 916.225 USD, so Python said 916.22 and Java said 916.23. Java had passed every test, because none of the agreed cases hit this. Before a new version may answer anyone, it has to pass the **gate**: enough matching answers in a row, and none that differ. Java 1.0 doesn't pass. Without the shadow, its prices would have reached customers, and nobody would have known that they had changed.

It would have reached the value of their accounts too. The demo's sample account holds 732.98 GBP, 1000.00 EUR and 250.00 USD. The customer is told 2216.22 USD, from Python's conversions. On Java's it would have been 2216.23.

### A person says which is right

What the pricing has to do is written in its **specification**. Version 1.0 says that an amount is rounded to 2 decimal places, and not what to do with exactly half a penny. Nobody had noticed, because every half penny among the test cases was one where both ways of rounding agree. So Java and Python both did what 1.0 said, and still gave different prices.

That is why the system stops here and doesn't choose. It can see that the two differ, and that no test covers the amount, so it offers the amount as a new test. It can't say what the right answer is. Python being in use doesn't make it right: a service that has run for years can have been wrong for years. In this story Python's way is the one to keep, because customers have been given those prices and the accounts hold them.

Your answer becomes version 1.1 of the specification: the rule, and the amount that brought it to light as a test. The **catalogue**, the list of every version and whether it may be used, now holds both, each with its **contract**, which says what it needs and what it gives. In 1.0 that is an amount that is `converted`. In 1.1 it is `converted, rounded-half-even`, and a later 1.x that leaves that out is refused.

Version 1.0 of the specification is then marked **deprecated**. Python was built for it, and carries on. But nothing new is brought in for it, and the mark says to use 1.1 instead. That is milder than withdrawn, which Java 1.0 is, because that gave wrong prices.

A contract is only what something says it does. Java 1.0 could have said that it followed 1.1, and been wrong. It takes the tests and the comparison to show that it's true.

So the system doesn't take a version's word for it. It sends each running version the tests of both specifications, and does so again within seconds of 1.1 being written. Java 1.0 passes all 11 of the first and fails one of the 12 of the second. Python passes them all without a line being changed, because it always rounded the way that 1.1 now asks for. So Python counts as meeting 1.1, though it was built for 1.0. From here, nothing may answer a customer until it passes all 12.

### Step 1b: Fix

The team corrects Java's rounding and releases Java 1.1, which passes the new test. Java 1.0 is marked **withdrawn** in the catalogue, so nobody picks it by mistake.

Java 1.1 is then compared in shadow, as 1.0 was. Thousands of answers now match in a row and the gate passes. The new test runs whenever Java is built, so the bug can't quietly return. Java has shown that it gives the same answers, but it hasn't served a real customer yet.

### Step 2: Canary

Java starts answering customers, first one call in ten and then half. A version that answers only a small share is called a **canary**, after the birds that miners took underground to warn them of gas. On those calls Python is still asked for its answer, so every answer Java gives is still checked. Python still answers everybody else. This step tests whether Java holds up with real customers, as well as whether its answers are correct.

### Step 3: Java answers everyone

The roles flip. Java answers every customer, which makes it the **serving** version, and Python becomes the shadow. The comparison keeps running in the other direction, which confirms that nothing broke in the handover. Python is now the one being checked.

### Step 3b: Python is switched off

With enough matching answers behind it, Python is switched off. Only Java is left. The pricing has moved from one language to another without the app's code changing at all.

## Story 1, act 2: into the app

### Step 4a: The module comes inside, as a shadow

Java answers every customer, but still over the network, from a second program. The Java pricing was written as a **module**, a piece of code that can run as a service or inside the app. So the app is rebuilt and restarted with the module inside it. This is the one move that needs a restart, because a running app can't take in code it wasn't built with. The Java service still answers every customer. The module inside the app answers every call too, in the background, and the two are compared, exactly as Java was compared with Python in step 1.

It needn't stop the app at all. The rebuilt app could be treated as a new version and earn its place the same way, compared with the old one first and then answering a share, so that the old app goes on until the new one has proved itself. That isn't built yet.

### Step 4b: The module answers a share

The module inside the app starts serving, first 1 customer in 10 and then half, with the service still checking every answer it gives. In act 1 you approved each of these steps. Here, one approval covers this step and the next, because you have already seen how each one is earned. The system goes on as soon as the evidence is in.

### Step 4c: The module answers everyone

The roles flip again. The module inside the app answers everyone, and the Java service checks it. The whole move is finished, so your approval of it is over. Switching the service off is a separate question, and the system asks it.

### Step 4: The service is switched off

With enough matching answers behind the module, the separate Java service is switched off. A question that once crossed the network to Python is now answered inside the app. There is one Java app, reached in small steps, and no customer got a wrong price on the way.

### The old specification goes too

Version 1.0 of the specification was deprecated in act 1, and kept because Python had been built for it. Now Python is off, and everything that still runs meets 1.1. So the system proposes withdrawing 1.0, and you approve. It stays on record, but nothing that was built for it may be used again.

The story began with a specification that had a gap. The work is now in Java, as you asked, and the gap is closed.

## Story 2: a shortcut nobody designed

In the first story you said what you wanted. Here something new turns up, and the system works out what it is good for. It begins with one Java app, as the first story ended.

### The account report makes too many calls

The account report follows a **recipe**, a list of steps, which was written by hand. The recipe loads what the account holds, converts each holding that isn't already in the report's currency with a call of its own, and adds them up. The sample account holds three things, one of them already in dollars, so that is four calls: one to load, two to convert, one to add up. The pension fund (`A-2002`) holds twenty, seventeen of them not in dollars, so valuing it takes nineteen. The cost grows with the account.

When the module came inside the app, the team added a batch converter beside it: one call converts a whole list, each amount converted and rounded on its own exactly as a single conversion would be, so the totals can't change. No recipe uses it. It has a contract in the catalogue too, which says that it rounds the way the pricing does.

### The planner works out a better way

Nobody rewrites the report. You ask the **planner** for an account's value. It works from the contracts in the catalogue and from what is running now, and finds a plan of three steps: load the holdings, convert them all in one batch, add them up. That is three calls, however many holdings an account has. The step that adds them up needs amounts that were rounded to the even digit, so a batch converter that didn't say it rounds that way would never be picked, however fast it was. Asked before the module came inside, it would have found no plan, because the batch converter only works inside the app.

The plan becomes a new recipe in the workshop, a private catalogue where new work is tried. No customer can be given its answer yet.

### It earns its place

The governor proposes running it beside the recipe in use, and you approve. Every report is now valued twice: the customer gets the total they always got, and the planner's recipe runs in the background on the same request. The evidence counts whether the totals matched, and what each run cost in calls. In the recorded run, every one of the reports matched, and the planner's recipe made 3 calls a report where the old one made 11.5 on average across the two accounts. The governor would hold back a recipe whose totals differed, or one that made more calls, however well it matched. With enough matching totals behind it, the governor proposes putting it into use, you approve, and it values every account from then on. The decision record shows both approvals, with the evidence.

The time each run took is recorded too, but it isn't the measure here. Every call is inside the app, so it takes almost no time, and the planner's recipe runs in the background just after the customer's, so its time isn't a fair comparison. The call count is exact, and it is what would cost time and money if a step ran as a service.

## What ties it together

- **The app's code stays fixed, and where its requests go changes.** Each step is a different address table behind the same line of code.
- **Trust is earned in order.** Java's answers are only compared at first (shadow). Then it answers a share of customers (canary), then all of them (serving). Bringing it inside the app repeats the same order, and only then is the service switched off. Each step relies on evidence from the one before.
- **The difference was planted, and it is the point.** When step 1 fails, the demo is working. Comparing catches something small that a code review would likely miss. It turns out to be a question that nobody had answered, and the answer is kept, with a test.
- **The tooling follows the same rule.** The parts that watch over the system can move in the same way, between running inside the app and running as services. Only a person moves them.
- **A person decides and the evidence informs.** Nothing changes that you haven't approved. The governor proposes each move by written rules, and you approve one step of it or all of it. The record keeps the two apart: what you approved, with your name, and each step that the system then made because you had, with its evidence. So it is always clear who is responsible.
- **After the move, the system improves itself.** A planner works out a recipe of its own from the contracts in the catalogue. The governor proposes comparing it and then putting it into use, each on your approval. It is worth using only if it gives the same results for less: in the second story, the same totals in 3 calls instead of one per holding.

## Where next

- [The article](article.md): the larger idea, with a picture of each step
- [The guide](guide.md): do each step yourself
- [The details](details.md): every command, setting and record
