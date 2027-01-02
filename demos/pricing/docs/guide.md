# Step-by-step guide: run the story yourself

This guide takes you through the whole demo on your own machine, one step at a time.

You have just taken charge of an app that quotes prices. The app is written in Java, but its prices come from a service: a separate program, written in Python, that the app asks over the network. It is separate because the pricing was already written in Python. You want one Java app: less to run and look after, and no network call for every price. No customer may get a wrong price on the way, that has to be shown by evidence, and nothing is switched over all at once.

A Java version of the pricing is compared with the Python one, and they turn out to round half a penny differently. No customer sees it. You say which way is right, that is written into what the pricing has to do, and Java is fixed. Then it takes over from Python in steps. Then the Java pricing moves inside the app in the same way: compared with the separate service first, then answering a share of customers, then everyone, and only then is the service switched off. The app's own code never changes.

There are five parts:

1. **[Move the work by hand](#part-1-move-the-call-by-hand).** You make each change yourself, and read the evidence.
2. **[Let the governor propose](#part-2-let-the-governor-propose).** The system reads the evidence and proposes each change, and you approve it.
3. **[Move the tooling](#part-3-move-the-tooling).** The parts that watch over the system can move too. Skip this on a first reading.
4. **[Try it yourself](#part-4-try-it-yourself).** A few experiments.
5. **[A cheaper way to value an account](#part-5-story-2-a-cheaper-way-to-value-an-account).** The system finds a shorter path, and it earns its place the same way.

Allow about 45 minutes, or ten for the two [narrated tours](#the-short-version-a-narrated-tour). Every output below is real. The tour's, and everything about the specification, the inventory and the proposals, was captured on 2 January 2027, and the rest from a fresh clone on 22 December 2026. `...` marks lines left out. Request IDs, timings and exact counts change on every run, because the traffic is random.

For why each step works, with no commands, read [the deep dive](deep-dive.md) first. For the full reference, see [the demo in detail](details.md).

## Before you start

You need:

- **Docker** with Compose v2 (Docker Desktop is fine, including on Apple silicon).
- **git**, **curl** and **jq**.
- Free ports **8080** (the app), **8000** and **8090** (the pricing services), and **8100** and **8110** (used in Part 3).

You don't need Java or Python installed. Everything is built inside containers. You need them only to run the tests yourself (Java 21, and [uv](https://docs.astral.sh/uv/) for Python).

Clone the repository and go to the demo directory. Every command in this guide runs from there.

```bash
git clone https://github.com/StrjeP/amorphic-mlp.git
```

```bash
cd amorphic-mlp/demos/pricing/run
```

From the top of the repository, `./pricing-demo` does the same as `./demo` here: `./pricing-demo tour`, for example.

Check that you have the two version tags. A tag marks the code as it was at one moment. The demo builds each Java version from its tag, so you can meet the bug without changing any code:

```bash
git tag -l
```

```text
pricing-calc-java/v1.0
pricing-calc-java/v1.1
```

The first time you start a step, Docker builds the programs it needs. That takes a few minutes for each on a first run. Later runs reuse them.

### Words you will meet

Each is explained again where it matters. This is the place to look one up.

| Word | What it means here |
|---|---|
| **Serving** | Answering customers |
| **Shadow** | Asked as well, but only to compare. Its answers are never sent to a customer |
| **Canary** | Answering a small share of customers, with every answer checked |
| **Gate** | What must be true before a version may go further: enough matching answers in a row, and none that differ |
| **Specification** | What the pricing has to do, with test cases that show it. It has versions of its own, and a program can meet more than one |
| **Address** | The full name of one version, such as `pkg:amorphic/pricing-calc@1.1?lang=java`: the pricing, version 1.1, in Java |
| **Address table** | The small file that says which version serves, which is the shadow or canary, and where each one is. Each new one gets the next number, and evidence starts again from nothing |
| **Local** and **remote** | Inside the app, and as a service, over the network |
| **Catalogue** | The list of every version and step there is, and whether each may be used |
| **Inventory** | What is running now, and whether it is well |
| **Governor** | The part that reads the evidence and proposes the next change |
| **Recipe** | The list of steps that makes one result, such as an account report |

## The short version: a narrated tour

If you want to see the stories before doing them step by step, run the tours. There is one for each. You approve each move by pressing Enter, and once you approve several steps together. A tour always starts afresh, so it clears away any earlier run. This is the first story:

```bash
./demo tour
```

Here is part of a real run, with `--no-pause`, which approves every proposal. It starts with Java and Python disagreeing:

```text
Act 1: from Python to Java
The team has written the pricing again in Java. You don't trust it yet, so it is only
compared: both are asked for every price, and customers get Python's answer.
  Sending 1200 quotes ... done
  Answered by: Python 1.0 (100%)
  Java gave 815 different prices, and no customer saw them. Take 732.98 GBP:
    Python says 916.22   Java says 916.23
  It comes to exactly half a penny. Java rounds it up, and Python doesn't. Java had
  passed every test, because nobody had written down which is right.
  Customers so far: 1769 quotes, 0 wrong

So the system can't tell. Somebody has to say, and that is you. Python being in use
doesn't make it right, but it is what your customers and your accounts already have.
  Written down, as version 1.1 of what the pricing has to do, with this price as a
  test. Both are sent the new tests:
    Python: 12 of 12 right
    Java:   11 of 12 right. Wrong: 732.98 GBP to USD
  Python needed no change. Java can go no further until it passes.
```

From there the system proposes each move. The part that does this is called the governor:

```text
  The system proposes: let Java answer 1 customer in 10, and keep checking it against Python
  Evidence: all 12 test cases right, and 2633 answers in a row matched, and none
  differed (1000 are needed)
  Approved (by --no-pause).
  Sending 1500 quotes ... done
  Answered by: Python 1.0 (89%), Java 1.1 service (11%)
  Compared: 320 answers, none differed
  Customers so far: 5726 quotes, 0 wrong
```

In act 2, the same happens again as the Java code moves inside the app. This time one approval covers three steps, and the system makes each one when its evidence is in:

```text
  The system proposes: let the code inside the app answer 1 customer in 10, then half, then everyone
  Evidence: all 12 test cases right, and 2596 answers in a row matched, and none
  differed (1000 are needed)

  This time you can approve the whole move at once. The system makes each step itself,
  when it has the evidence for it. If one answer differs, your approval ends and it has
  to ask again.
  Approved (by --no-pause).

  The system lets it answer 1 customer in 10, after 2596 matching answers in a row
  The system lets it answer half, after 113 matching answers in a row
  The system lets it answer everyone, after 1005 matching answers in a row
```

It ends with a summary:

```text
What just happened
  The pricing moved:   Python service -> Java service -> inside the app
  Customers got:       15577 quotes, 0 wrong
  Caught in time:      815 wrong prices from Java 1.0
  Now written down:    how half a penny is rounded, with a test for it
  Approved by:         the tour, 9 times, once for a whole move of 3 steps
                       Every step is on record, with its evidence
```

The second story is a tour of its own. It starts from one Java app, where the first one ends, and takes about two minutes:

```bash
./demo tour shortcut
```

There the system works out a shorter way to do a job, and that has to earn its place too:

```text
The team has added a converter that takes a whole list at once, but nothing uses it. You
ask the system for a better way, and it works one out:
  Load the holdings, convert them all at once, add them up. That is 3 calls, however
  many holdings there are.
  ...
  The system proposes: compare the new way with the one in use, on every report
  Approved (by --no-pause).
  Valuing accounts, 75 times each ... done
  Compared: 186 reports, none differed
  Calls per report, on average: 11.5 the old way, 3.0 the new way
  Customers so far: 1181 quotes and 162 account reports, 0 wrong
```

```text
What just happened
  Found by the system: 3 calls to value the pension fund, not 19. Nobody designed it
  Customers got:       197 account reports and 1425 quotes, 0 wrong
  Approved by:         the tour, 2 times: to compare it, and to use it
                       Every step is on record, with its evidence
```

To see how the system changed shape, draw it from what the last tour recorded:

```bash
./demo picture
```

It writes `demos/pricing/run/.run/picture.html` and opens it: one picture for each change to where requests go, with who answered, the share each answered, what changed and who decided. If accounts were valued, the account report is below them: the steps of each recipe that ran, and how many calls a report took, before and after the planner's recipe was published. It is drawn from the records, not from the story, so it also shows anything the story leaves out. Before any run, it draws a tour kept in `demos/pricing/run/pictures/`. `./demo picture --list` says the same in words.

The rest of this guide does the same moves one at a time, so you can look at each one closely: by hand in Part 1, then with the governor in Part 2. Run `./demo down` before Part 1, so your output matches the guide's.

## Look around first

Three things are worth seeing before you run anything.

**What the app asks for.** The app never says who should do the pricing. In `demos/pricing/app/src/main/java/dev/amorphic/demo/QuoteController.java` it only asks for a result, which the demo calls an **outcome**. Here, a quote:

```java
Run run = outcomes.quote(id, value, from, to);
```

The system underneath looks up the quote's recipe in the catalogue, `demos/pricing/run/catalogue.yaml`, and runs it. A quote is one step, `convert`, which asks for the pricing. The account report (`./demo report`) is a recipe of three steps:

```yaml
  - entry: pkg:outcome/account-value@1.0
    recipe:
      steps:
        - name: positions          # what the account holds
          capability: pkg:amorphic/positions
        - name: convert            # once for each position, skipping any already in the report's currency
          capability: pkg:amorphic/pricing-calc
          each: positions.positions
        - name: total              # add them up
          capability: pkg:amorphic/sum
```

(Shortened here; the file has the full recipe.) These lines are the same in every step. What changes is where the pricing calls go.

**An address table.** Where they go is written in a small file. Here is step 0, `addresses/stage-0.yaml`:

```yaml
capabilities:
  pricing-calc:
    serve:
      address: pkg:amorphic/pricing-calc@1.0?lang=python
      binding: { type: remote, url: http://py-pricing:8000 }
```

- The **address** names the version: pricing-calc 1.0, written in Python.
- The **binding** says how to reach it: `remote`, at a URL.
- The **role** says what it does: `serve` answers customers.

Each step is a different table. `./demo diff` shows what changes between two steps:

```bash
./demo diff 0 1
```

```diff
--- stage-0.yaml
+++ stage-1.yaml
@@ -3,3 +3,6 @@
     serve:
       address: pkg:amorphic/pricing-calc@1.0?lang=python
       binding: { type: remote, url: http://py-pricing:8000 }
+    shadow:
+      address: pkg:amorphic/pricing-calc@1.0?lang=java
+      binding: { type: remote, url: http://java-pricing:8080 }
```

**The planted difference.** When an amount lands exactly on half a penny, Java 1.0 always rounds it up. Python rounds it to the nearest even digit. So they agree on almost everything, but not when the digit before the 5 is even. For example, 10.02 GBP × 1.25 is 12.525 USD: Python says 12.52, Java 1.0 says 12.53. The fix in 1.1 is one line:

```bash
git diff pricing-calc-java/v1.0 pricing-calc-java/v1.1 -- pricing-calc-java/pricing-calc-core/src/main
```

```diff
-    static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
+    static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
```

The Java 1.0 build passes its own tests, because the test cases it shares with Python don't include an amount like that. They were left out on purpose, because that is how a real rewrite would slip through. What the pricing has to do, its **specification**, has the same gap: version 1.0 says only that an amount is rounded to 2 decimal places. You close that gap in step 1, when you say which answer is right.

## Part 1: Move the call by hand

### Step 0: The starting point

![Step 0: the app depends on one external Python service](images/stage-0-baseline.svg)

```bash
./demo step 0
```

```bash
./demo quote 10.02
```

```json
{
  "amount": "12.52",
  "currency": "USD",
  "servedBy": "pkg:amorphic/pricing-calc@1.0?lang=python",
  "binding": "remote",
  "outcome": "pkg:outcome/quote@1.0",
  "requestId": "2bf41f7f-f48c-4d0c-a702-5b8584d56610"
}
```

Every answer says which version gave it (`servedBy`) and whether that was over the network (`remote`) or inside the app (`local`). Python serves everything, and the rest is measured against that.

### Step 1: Shadow, and the two disagree

![Step 1: Java 1.0 is shadowed and caught disagreeing on rounding](images/stage-1-shadow.svg)

Java 1.0 arrives, but nobody trusts it yet. It becomes the **shadow**: every call also goes to Java in the background and the two answers are compared. Customers still only get Python's answer.

```bash
./demo step 1
```

```text
Switched without restarting the app. This is address table 2:
  serves: Python 1.0 as a service
  shadow: Java 1.0 as a service, asked too and only compared

Step 1 is up. Running: app py-pricing java-pricing
```

The app took on the new table **without restarting**. Tables are numbered, and evidence starts again with each new one. `./demo` prints "Python 1.0" and "Java 1.0" for the two addresses in the table; the addresses themselves are in the table and in anything printed as JSON, where the table's number is called `generation`.

Now send traffic: 1,200 quotes, about one in five using a half-penny amount.

```bash
./demo traffic
```

Then ask the **gate**, which passes only once the last 1,000 answers compared have matched and none has differed:

```bash
./demo gate
```

```text
To pass, the last 1000 answers compared must all match, and none may have differed since this step began.

  Python 1.0 answered, and Java 1.0 as a service was asked too:
    1200 compared, 823 matched, 377 differed; the last 0 in a row matched
GATE FAILED
  the last to differ: 0.02 GBP in USD. Python 1.0 said 0.02, Java 1.0 said 0.03  (request traffic-1797971033-1200)
```

**This failure is the demo working.** Java 1.0 passed every test, but comparing it on real requests caught it disagreeing on 377 of 1,200, and no customer saw its answers. Every comparison is also written to the app's log (`./demo logs app`).

The same difference reaches an account report. Value the sample account, which holds 732.98 GBP, 1000.00 EUR and 250.00 USD:

```bash
./demo report
```

```json
{
  "account": "A-1001",
  "currency": "USD",
  "total": "2216.22",
  "positions": [
    { "name": "Pounds", "amount": "732.98", "currency": "GBP", "value": "916.22",
      "convertedBy": "pkg:amorphic/pricing-calc@1.0?lang=python" },
    { "name": "Euros", "amount": "1000.00", "currency": "EUR", "value": "1050.00",
      "convertedBy": "pkg:amorphic/pricing-calc@1.0?lang=python" },
    { "name": "Cash", "amount": "250.00", "currency": "USD", "value": "250.00",
      "convertedBy": null }
  ],
  "outcome": "pkg:outcome/account-value@1.0",
  "requestId": "85e8851c-4fa1-4be9-8663-cdefbbe6b2ae"
}
```

The customer gets Python's conversions, and the cash needed none. Java 1.0 was asked too, in the background, and the app worked out what the account would have been worth on its answers. That total was never sent; it is in the evidence:

```bash
curl -s localhost:8080/evidence | jq -c '.outcomes[] | select(.outcome == "pkg:outcome/account-value@1.0") | {served: .lastMismatch.served.amount, shadow: .lastMismatch.shadow.amount}'
```

```text
{"served":"2216.22","shadow":"2216.23"}
```

### Say which answer is right

Which of the two is wrong? Nothing says. Both do what the specification asks for, since it never mentions half a penny, and no test case has such an amount. So the system can't tell, and a person has to.

Take 732.98 GBP, which is exactly 916.225 USD. Python says 916.22, and Java says 916.23. Python isn't right just because it is in use, but its prices are the ones that customers have been given and that the accounts hold. So you decide to keep its way:

```bash
./demo answer 732.98 916.22
```

```text
Version 1.1 of what the pricing has to do is published
  What it adds:    exactly half a penny is rounded to the even digit, so 732.98 GBP is 916.22 USD
  Its test cases:  version 1.0's, and this request
  Version 1.0:     deprecated. What was built for it carries on, and nothing new is brought in for it.
  Python and Java are being sent the new test case now. See how they do: ./demo inventory
```

Your answer is now version 1.1 of the **specification**, which is an entry in the catalogue, apart from any program that does it. Version 1.0 is marked **deprecated**: it still counts, but it has a known problem, and the mark says to use 1.1 instead.

Within a few seconds, both have been sent the new test case:

```bash
./demo inventory
```

```text
...
Which versions of the specification each one meets, shown by sending it their test cases:
  Java 1.0: meets 1.0 (11 of 11 right), but not 1.1 (11 of 12 right, wrong: 732.98 GBP to USD)
  Python 1.0: meets 1.0 (11 of 11 right) and 1.1 (12 of 12 right)
...
```

Python passes it without any change, because it always rounded that way. Java 1.0 doesn't, so it can go no further.

### Step 1b: Fix

![Step 1b: Java 1.1 earns evidence in shadow](images/stage-1b-fix.svg)

The team fixes Java, and releases it as Java 1.1:

```bash
./demo release
```

```text
Java 1.1 is in the catalogue, and Java 1.0 is withdrawn. Nothing runs it yet: ./demo propose
```

Java 1.1 takes Java 1.0's place as the shadow. It's a new address, so its evidence starts from zero.

```bash
./demo step 1b
```

```bash
./demo traffic
```

```bash
./demo gate
```

```text
  Python 1.0 answered, and Java 1.1 as a service was asked too:
    1200 compared, 1200 matched, 0 differed; the last 1200 in a row matched
GATE PASSED
```

Java now gives the same answers, but it hasn't served a customer yet.

### Step 2: Canary

![Step 2: Java serves a growing share while Python keeps checking it](images/stage-2-canary.svg)

Java becomes the **canary**: it serves 10% of calls. On those calls Python is still asked too, so every answer Java serves is checked.

```bash
./demo step 2
```

```bash
./demo traffic --requests 1500
```

At 10%, only about one call in ten is compared, so ask the gate for 100 matches instead of 1,000:

```bash
./demo gate 100
```

```text
  Java 1.1 as a service answered, and Python 1.0 was asked too:
    123 compared, 123 matched, 0 differed; the last 123 in a row matched
GATE PASSED
```

Then raise it to half of all calls, and ask for the full 1,000 again:

```bash
./demo step 2 --weight 50
```

```bash
./demo traffic --requests 2500
```

```bash
./demo gate
```

```text
  Java 1.1 as a service answered, and Python 1.0 was asked too:
    1255 compared, 1255 matched, 0 differed; the last 1255 in a row matched
GATE PASSED
```

### Step 3: Java serves everyone

The roles flip: Java becomes the serving version, and Python becomes its shadow. The comparison keeps running, now in the other direction.

```bash
./demo step 3
```

```diff
     serve:
-      address: pkg:amorphic/pricing-calc@1.0?lang=python
-      binding: { type: remote, url: http://py-pricing:8000 }
-    canary:
       address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }
-      weight: 50
+    shadow:
+      address: pkg:amorphic/pricing-calc@1.0?lang=python
+      binding: { type: remote, url: http://py-pricing:8000 }
```

```bash
./demo traffic
```

```bash
./demo gate
```

```text
GATE PASSED
```

### Step 3b: Python is switched off

![Step 3b: Java takes over and Python is scaled to zero](images/stage-3-deprecate.svg)

Python is switched off.

```bash
./demo step 3b
```

```text
Step 3b is up. Running: app java-pricing
```

```bash
./demo traffic --requests 200
```

```bash
./demo evidence
```

```json
{
  "generation": 7,
  "served": [
    {
      "address": "pkg:amorphic/pricing-calc@1.1?lang=java",
      "binding": "remote",
      "total": 200
    }
  ],
  "comparisons": [],
  "outcomes": [],
  "departures": []
}
```

The pricing has changed language, and the app's code hasn't changed. Most migrations stop here.

Java serves every customer, but still over the network, from a second program to run. The pricing was written as a **module**, a piece of code that can run as a service or inside the app. The next moves bring it inside, and it earns its place the same way Java earned it against Python.

### Step 4a: The module comes inside, as a shadow

The app is rebuilt and restarted with the module inside. The module serves no one yet: it answers every call in the background, and its answers are compared with the service's.

```bash
./demo step 4a
```

```diff
     serve:
       address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }
+    shadow:
+      address: pkg:amorphic/pricing-calc@1.1?lang=java
+      binding: { type: local }
```

```text
Rebuilding and restarting the app with the pricing module inside (a running app can't take in new code)
Step 4a is up. Running: app java-pricing
```

This is the one step that needs a restart, because a running app can't take in code it wasn't built with. Putting code inside the app like this is called **folding it in**. Every move after it happens while the app runs.

```bash
./demo traffic
```

```bash
./demo evidence | jq '.comparisons[] | {instances, total, mismatches}'
```

```json
{
  "instances": {
    "served": "pkg:instance/java-pricing-v1.1",
    "shadow": "pkg:instance/pricing-calc-1.1?host=demo-app-foldin"
  },
  "total": 1200,
  "mismatches": 0
}
```

The same version, 1.1, compared with itself in two places: the service (`pkg:instance/java-pricing-v1.1`) and the module inside the app (`pkg:instance/pricing-calc-1.1?host=demo-app-foldin`, where the host is the app). Addresses that start `pkg:instance/` name one running copy, where the others name a version. `./demo gate` passes.

### Step 4b: The module answers a share

```bash
./demo step 4b
```

```diff
-    shadow:
+    canary:
       address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: local }
+      weight: 10
```

```text
Switched without restarting the app. This is address table 2:
  serves: Java 1.1 as a service
  canary: Java 1.1 inside the app, for 10% of calls, with every answer checked
```

```bash
./demo traffic --requests 1500
```

```bash
./demo gate 100
```

```text
  Java 1.1 inside the app answered, and Java 1.1 as a service was asked too:
    147 compared, 147 matched, 0 differed; the last 147 in a row matched
GATE PASSED
```

As in step 2, only the canary's calls are compared, hence the lower bar. `./demo step 4b --weight 50` raises the share to half.

### Step 4c: The module is the serving version

```bash
./demo step 4c
```

```text
Switched without restarting the app. This is address table 3:
  serves: Java 1.1 inside the app
  shadow: Java 1.1 as a service, asked too and only compared
```

The module serves everyone, and the service checks it. After `./demo traffic`, `./demo gate` passes with 1200 of 1200.

### Step 4: The service is switched off

![Step 4: folded in, same address, new shape](images/stage-4-fold-in.svg)

```bash
./demo step 4
```

```diff
       binding: { type: local }
-    shadow:
-      address: pkg:amorphic/pricing-calc@1.1?lang=java
-      binding: { type: remote, url: http://java-pricing:8080 }
```

```text
Switched without restarting the app. This is address table 4:
  serves: Java 1.1 inside the app
Step 4 is up. Running: app
```

```bash
./demo quote 732.98
```

```json
{
  "amount": "916.22",
  "currency": "USD",
  "servedBy": "pkg:amorphic/pricing-calc@1.1?lang=java",
  "binding": "local",
  "outcome": "pkg:outcome/quote@1.0",
  "requestId": "3aae81e1-2561-44bb-a56d-af55498b4cae"
}
```

The app asks the same question at the same address, and gets the same answer to the amount that started it all. The separate Java service has gone, and only the app is running. That's the end of the first story: one Java app with the pricing inside it, reached in small steps.

The account report runs the same three steps, now with every conversion inside the app:

```bash
./demo report | jq -c '{total, positions: [.positions[] | {name, value, convertedBy}]}'
```

```text
{"total":"2216.22","positions":[{"name":"Pounds","value":"916.22","convertedBy":"pkg:amorphic/pricing-calc@1.1?lang=java"},{"name":"Euros","value":"1050.00","convertedBy":"pkg:amorphic/pricing-calc@1.1?lang=java"},{"name":"Cash","value":"250.00","convertedBy":null}]}
```

## Part 2: Let the governor propose

In Part 1 you read the gate and chose each next table. Now the **governor** does the reading. It looks at the **inventory**, which says what is running, whether each part is well, and what the comparisons found. It applies a list of rules, and proposes the next address table. **It applies nothing that you haven't approved.**

The rules are in `governor-rules.yaml`, tried in order. Start again from step 1. You make that step by hand, and then say what you are after:

```bash
./demo down
```

```bash
./demo step 1
```

```bash
./demo want java
```

```text
Recorded: "The pricing should be in Java" (you). Each proposal towards it will quote that.
```

```bash
./demo traffic
```

```bash
./demo propose
```

```text
Holding: the governor proposes nothing until somebody looks into this (rule hold-on-mismatch)
  The versions disagree. Nothing moves until somebody understands why, and it is fixed.
  - Python 1.0 vs Java 1.0 as a service: 340 of 1200 answers differed
  - outcome quote@1.0: the shadow's result differed in 340 of 1200; the last time, {"currency":"USD","amount":"272.62"} was served and the shadow gave {"amount":"272.63","currency":"USD"}
  - no test case of version 1.0 of the specification asks for amount 0.02, from GBP, to USD: Python 1.0 says 0.02, and Java 1.0 says 0.03
  - no test case of version 1.0 of the specification asks for amount 0.10, from EUR, to USD: Python 1.0 says 0.10, and Java 1.0 says 0.11
  - no test case of version 1.0 of the specification asks for amount 20.02, from GBP, to USD: Python 1.0 says 25.02, and Java 1.0 says 25.03
```

The governor won't go on, and can't say which of them is right. But it has looked through the test cases, and found that none asks for an amount like these. So it offers some, each with both answers. Any of them would do. Give it the same one as before:

```bash
./demo answer 732.98 916.22
```

Wait a few seconds, and ask again:

```bash
./demo propose
```

```text
Holding: the governor proposes nothing until somebody looks into this (rule hold-until-it-meets-the-newest)
  The version on its way in doesn't do all that the newest specification says. It can't answer anyone until it does.
  - Java 1.0 got 1 of the 12 test cases of version 1.1 of the specification wrong: 732.98 GBP to USD
```

Now it knows what is wrong, and with which version. The team's fix is next:

```bash
./demo release
```

```bash
./demo propose
```

```text
Proposal g1-replace-withdrawn-shadow
  asked for: "The pricing should be in Java" (you)
  why:       A person withdrew the version being compared, so it may not be used. Compare the newest version instead.
  rule:      replace-withdrawn-shadow
...
  leads to:  step 1b

Proposed change:
--- live (address table 1)
+++ proposal g1-replace-withdrawn-shadow
@@ -4,5 +4,5 @@
       address: pkg:amorphic/pricing-calc@1.0?lang=python
       binding: { type: remote, url: http://py-pricing:8000 }
     shadow:
-      address: pkg:amorphic/pricing-calc@1.0?lang=java
+      address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }

Nothing changes until a human approves it:  ./demo approve g1-replace-withdrawn-shadow
```

The line `asked for` is your instruction. Every proposal that works towards it quotes it, so you can see what it is for. It approves nothing.

The proposal is exactly step 1b. Approve it:

```bash
./demo approve
```

```text
Approving g1-replace-withdrawn-shadow
Switched without restarting the app. This is address table 2.

Now running: app py-pricing java-pricing  (step 1b)
```

Ask again straight away, and it waits. A new table has no evidence yet:

```bash
./demo propose
```

```text
Waiting: the governor won't propose yet
  - only 0 of the 100 calls needed have been answered since address table 2 went live
```

From here the pattern repeats: **traffic, propose, approve.**

```bash
./demo traffic
```

```bash
./demo propose
```

```text
Proposal g2-shadow-to-canary
  asked for: "The pricing should be in Java" (you)
  why:       The new version has given the same answer enough times in a row. Let it answer a few customers.
  evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 1200 answers in a row matched, and none differed (1000 are needed), comparing Python 1.0 vs Java 1.1 as a service
  rule:      shadow-to-canary
  leads to:  step 2
```

```bash
./demo approve
```

Keep going. The canary steps need more traffic, because only canary calls are compared:

| Traffic | The governor proposes | Evidence in the captured run | Approve, and you're at |
|---|---|---|---|
| `./demo traffic --requests 1500` | `raise-canary` | 333 in a row matched (100 needed) | step 2 at 50% |
| `./demo traffic --requests 2500` | `promote` | 2,645 in a row matched (1,000 needed) | step 3 |
| `./demo traffic` | `retire-shadow` | 2,638 in a row matched (1,000 needed) | step 3b; Python is stopped |
| `./demo traffic --requests 200` | `shadow-in-process` | no gate: there is nothing newer, and 1.1 may run inside the app | step 4a; the app is restarted with the module inside |

(The counts are from the tour's run, where a steady stream of quotes runs alongside the traffic, so yours will be lower.)

Approving `shadow-in-process` asks the governor first, which says that the app has to be rebuilt, because it wasn't built with the module. `./demo approve` then rebuilds and restarts it with the module inside, on the new table:

```text
Approved g7-shadow-in-process. The app has to be rebuilt first:
  This runs pricing-calc inside the app, and the running app wasn't built with it. Rebuild and restart the app with it inside, then apply this table (./demo approve does both).
...
Rebuilding and restarting the app with the pricing module inside (a running app can't take in new code)
Step 4a is up. Running: app java-pricing
```

That is the only move that needs a restart.

### Approve a whole move

You have now seen each of these steps earned once: a few customers, then half, then everyone. The module inside the app goes through them again. This time you can approve all three together:

```bash
./demo traffic
```

```bash
./demo propose
```

```text
Proposal g1-in-process-to-canary
  why:       The module inside the app has given the same answer as the service enough times in a row. Let it answer a few customers.
  evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 1200 answers in a row matched, and none differed (1000 are needed), comparing Java 1.1 as a service vs Java 1.1 inside the app
  rule:      in-process-to-canary
  leads to:  step 4b
...
Nothing changes until a human approves it:  ./demo approve g1-in-process-to-canary

Or approve the whole move at once:  ./demo approve g1-in-process-to-canary --whole-move
  Let Java 1.1 inside the app answer 10% of calls, then 50%, then every call. Each step needs its own evidence first, and one answer that differs ends the approval.
```

This changes who is asked, and not what is checked. Each step still waits for its own evidence:

```bash
./demo approve --whole-move
```

```text
Approving g1-in-process-to-canary and the rest of its move
Switched without restarting the app. This is address table 2.

Now running: app java-pricing  (step 4b)
The system makes the next steps itself, as calls come in and each step's evidence is complete.
See what it has done:  ./demo decisions    Stop it:  ./demo take-back
```

Send enough traffic for all of it, and watch the governor carry on by itself:

```bash
./demo traffic --requests 4000
```

```bash
./demo decisions
```

```text
  2027-01-02 16:44:42  you approved a whole move
      what:      Let Java 1.1 inside the app answer 10% of calls, then 50%, then every call. Each step needs its own evidence first, and one answer that differs ends the approval.
  2027-01-02 16:44:42  the system made g1-in-process-to-canary, as you approved in advance (rule in-process-to-canary)
      why:       The module inside the app has given the same answer as the service enough times in a row. Let it answer a few customers.
      evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 1200 answers in a row matched, and none differed (1000 are needed)
      result:    step 4b (address table 2)
  2027-01-02 16:44:52  the system made g2-raise-canary, as you approved in advance (rule raise-canary)
      why:       Every answer it gave was checked, and matched. Let it answer more customers.
      evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 106 answers in a row matched, and none differed (100 are needed)
      result:    step 4b at weight 50 (address table 3)
  2027-01-02 16:45:10  the system made g3-promote, as you approved in advance (rule promote)
      why:       It has answered half the customers, and every answer matched. Let it answer them all, and keep the old one to check it.
      evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 1013 answers in a row matched, and none differed (1000 are needed)
      result:    step 4c (address table 4)
  2027-01-02 16:45:10  the system ended the approval of the whole move
      why:       Java 1.1 answers everyone, so the move is finished.
```

The record keeps what you approved apart from what the system then did because of it. Your approval ended when the move did. So for the last change, the governor asks again:

| Traffic | The governor proposes | Evidence in the captured run | Approve, and you're at |
|---|---|---|---|
| `./demo traffic` | `retire-service` | 2,708 in a row matched (1,000 needed) | step 4; the Java service is stopped |

(That count is from the tour's run too.)

If one answer had differed on the way, your approval would have ended there, and nothing more would have moved until somebody had looked into it. It stops, and doesn't go back: the module would go on answering the share it had reached until you moved it. You can also end it yourself, with `./demo take-back`.

### The record

Every approval was recorded, with who approved it, the rule, the reason and the evidence. So were the tables you applied by hand, and the restart. Who approved comes from `DEMO_APPROVER`, or your login name:

```bash
./demo decisions
```

Here is the run from [the short version](#the-short-version-a-narrated-tour), which started from step 0. With `--no-pause` nobody was asked, so it says `the tour` where yours will have a name:

```text
  2027-01-02 16:51:48  the tour applied stage-0.yaml by hand, deploying the app
      result:    step 0 (address table 1)
  2027-01-02 16:51:49  the tour asked: "The pricing should be in Java"
  2027-01-02 16:51:53  the tour applied stage-1.yaml by hand
      result:    step 1 (address table 2)
  2027-01-02 16:52:09  the tour said that 732.98 GBP is 916.22 USD, and published version 1.1 of what the pricing has to do, which says how half a penny is rounded
      result:    the published catalogue at change 37
  2027-01-02 16:52:12  the tour released Java 1.1, with its rounding fixed, and withdrew Java 1.0
      result:    the published catalogue at change 39
  2027-01-02 16:52:15  the tour approved g2-replace-withdrawn-shadow (rule replace-withdrawn-shadow)
      why:       A person withdrew the version being compared, so it may not be used. Compare the newest version instead.
      result:    step 1b (address table 3)
  ...
  2027-01-02 16:53:34  the tour approved g7-shadow-in-process (rule shadow-in-process), which needs the app redeployed
      why:       One version answers everyone, there is nothing newer, and it may run inside the app. Restart the app with it inside, and compare it with the service before it answers anyone.
      result:    step 4a, once the app is redeployed
  2027-01-02 16:53:42  the app was redeployed for g7-shadow-in-process, as the tour approved
      result:    step 4a (address table 1)
  2027-01-02 16:53:57  the tour approved a whole move
      what:      Let Java 1.1 inside the app answer 10% of calls, then 50%, then every call. Each step needs its own evidence first, and one answer that differs ends the approval.
  2027-01-02 16:53:57  the system made g1-in-process-to-canary, as the tour approved in advance (rule in-process-to-canary)
      why:       The module inside the app has given the same answer as the service enough times in a row. Let it answer a few customers.
      evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 2596 answers in a row matched, and none differed (1000 are needed)
      result:    step 4b (address table 2)
  ...
  2027-01-02 16:54:12  the system ended the approval of the whole move
      why:       Java 1.1 answers everyone, so the move is finished.
  2027-01-02 16:54:25  the tour approved g4-retire-service (rule retire-service)
      why:       The module inside the app answers everyone, and the service still agrees every time. Switch the service off.
      evidence:  2708 answers in a row matched, and none differed (1000 are needed)
      result:    step 4 (address table 5)
  2027-01-02 16:54:29  the tour approved g5-withdraw-old-spec (rule withdraw-old-spec)
      why:       This version of the specification has a known problem, and nothing that runs was built for it. Withdraw it, so that nothing is built for it again.
      evidence:  what runs now meets version 1.1 of the specification: Java 1.1
      result:    the published catalogue at change 40
```

### The old specification goes

One thing is left over. Version 1.0 of the specification was kept because Python had been built for it, and Python is off:

```bash
./demo traffic --requests 200
```

```bash
./demo propose
```

```text
Proposal g1-withdraw-old-spec
  why:       This version of the specification has a known problem, and nothing that runs was built for it. Withdraw it, so that nothing is built for it again.
  evidence:  what runs now meets version 1.1 of the specification: Java 1.1
  rule:      withdraw-old-spec

Proposed change to the published catalogue:
  withdraw version 1.0 of the specification, so that nothing built for it may be used any more
  It adds one change to the catalogue, setting version 1.0 of the specification's lifecycle.

Nothing changes until a human approves it:  ./demo approve g1-withdraw-old-spec
```

```bash
./demo approve
```

It stays on record, but nothing that was built for it may be used any more. Now there's nothing left to do:

```bash
./demo propose
```

```text
No proposal
  there is no move to make. pricing-calc: Java 1.1 answers everyone, inside the app, so it has nowhere further to go
```

Every proposal in Part 2 that moved the work was exactly the step file you applied by hand in Part 1. The tests check that they are exactly the same.

## Part 3: Move the tooling

You can skip this part on a first reading. It shows that the catalogue, inventory and governor are parts like any other. They have addresses in the same address table, so they can move too: inside the app (`local`, the default) or as services of their own (`remote`). Whatever asks them doesn't change. `./demo inventory` and `./demo propose` call the app as before, and the app sends each call where the table says.

The app asks the catalogue what it needs to know (a quote's recipe, how to reach a version) and keeps the answers, so a quote doesn't wait on it, and the catalogue tells the app whenever the file changes and what changed.

Only a human moves the tooling. The governor never proposes it. Start afresh, since Python may not be used any more where Part 2 ended:

```bash
./demo down
```

```bash
./demo step 1b
```

Going straight to this step puts Java 1.1, and the specification it was built for, in the catalogue for you.

```bash
./demo tooling remote
```

```diff
+  catalogue:
+    serve:
+      address: pkg:amorphic/catalogue@0.1?lang=java
+      binding: { type: remote, url: http://catalogue:8080 }
+  inventory:
+    serve:
+      address: pkg:amorphic/inventory@0.1?lang=java
+      binding: { type: remote, url: http://inventory:8080 }
+  governor:
+    serve:
+      address: pkg:amorphic/governor@0.1?lang=java
+      binding: { type: remote, url: http://governor:8080 }
```

```text
Starting tooling services: catalogue inventory governor

Switching to the new table (tooling: catalogue remote, inventory remote, governor remote)
Switched without restarting the app. This is address table 2:
  serves: Python 1.0 as a service
  shadow: Java 1.1 as a service, asked too and only compared
```

Moving the tooling is a new table, so send traffic again, then look:

```bash
./demo traffic
```

```bash
./demo inventory
```

```text
Inventory: READY  (address table 2, from tooling: catalogue remote, inventory remote, governor remote)

Where calls go, and whether each part answers its health check:
  serve    Python 1.0 as a service: answers (5 ms), as py-pricing-v1.0
  shadow   Java 1.1 as a service: answers (4 ms), as java-pricing-v1.1
  serve    catalogue 0.1 as a service: answers (4 ms), as catalogue-v0.1
  serve    inventory 0.1 as a service: answers (5 ms), as inventory-v0.1
  serve    governor 0.1 as a service: answers (5 ms), as governor-v0.1

Where each version stands (a service counts as running only while it answers and says which version it is):
  Python 1.0 at http://py-pricing:8000: confirmed since 2027-01-02 16:39:28
  Java 1.1 at http://java-pricing:8080: confirmed since 2027-01-02 16:39:28
  catalogue 0.1 at http://catalogue:8080: confirmed since 2027-01-02 16:39:44
  inventory 0.1 at http://inventory:8080: confirmed since 2027-01-02 16:39:44
  governor 0.1 at http://governor:8080: confirmed since 2027-01-02 16:39:44

Which versions of the specification each one meets, shown by sending it their test cases:
  Java 1.1: meets 1.0 (11 of 11 right) and 1.1 (12 of 12 right)
  Python 1.0: meets 1.0 (11 of 11 right) and 1.1 (12 of 12 right)

Evidence since address table 2 went live (100 calls are needed): 1200 answered
  Python 1.0 compared with Java 1.1 as a service: 1200 answers, 0 differed
    what they ran on: pkg:topology/quote?hash=9da75f02b0c3395829deb0d42e0b496eb5836834deae9fd5dc33d33ca75f679b
  quote@1.0 as a whole: 1200 results, 0 differed
Catalogue: change 39, remote at http://catalogue:8080, up to date
  also read, as it points there: the workshop, at change 2
```

The second part follows each version that runs as a service. They are all *confirmed*: each one answers, and says it is that version. One that is replaced or switched off has *ended*, and stays on record.

The third part says which versions of the specification each one meets, shown by sending it their test cases.

The `Catalogue` line says which state of the catalogue the app is working from (the number of its last change), where the catalogue is, and that the app is up to date with it. If the catalogue service stopped, the app would carry on with the answers it holds, and the line would say OUT OF TOUCH.

The line under it names a second catalogue, the workshop, where new work is tried in private before anyone else can see it. Story 1 doesn't use it; [Part 5](#part-5-story-2-a-cheaper-way-to-value-an-account) does.

That answer came from the inventory service, and `./demo propose` now goes to the governor service:

```bash
./demo propose
```

```text
Proposal g2-shadow-to-canary
...
  evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 1200 answers in a row matched, and none differed (1000 are needed), comparing Python 1.0 vs Java 1.1 as a service
  rule:      shadow-to-canary
  leads to:  step 2
```

```bash
./demo approve
```

```text
Now running: app py-pricing java-pricing catalogue inventory governor  (step 2)
```

The proposal left the tooling entries alone. Step changes and approvals keep the tooling where it is. Move it back with:

```bash
./demo tooling local
```

You can also move just one: `./demo tooling remote catalogue`.

`demos/pricing/run/catalogue.yaml` is a log of changes: each one names an entry and sets some of what the catalogue says about it, and the catalogue's change number is the number of the last change. The running demo works on a copy, `demos/pricing/run/.run/records/catalogue.yaml`, because the governor writes to it when a person approves publishing a recipe; the copy goes when you run `./demo down`. To see a change reach the app, add one at the end of the copy, such as a new description for `sum`:

```yaml
  - entry: pkg:amorphic/sum
    about: { kind: capability, description: Adds up amounts in one currency. }
```

Run `./demo inventory` again: the catalogue is at change 40 within about a second. The change is checked first, and one that doesn't make sense is refused: `kind: gadget` would be, because there is no such kind. Changing or removing an earlier line is refused too, so nothing is ever lost from the catalogue. To stop using a version, add a change that withdraws it. [The demo in detail](details.md) has the whole run ("The catalogue").

## Part 4: Try it yourself

Each experiment starts with its own setup.

**Stop a service and watch the inventory notice.** Every time you ask, the inventory sends each part a health check, which is a small request that a program answers if it is well. After Part 3 you're in step 2, so send some traffic and then stop Java:

```bash
./demo traffic
```

```bash
docker compose stop java-pricing
```

```bash
./demo inventory
```

```text
Inventory: NOT READY  (address table 4, from tooling: catalogue local, inventory local, governor local)

Where calls go, and whether each part answers its health check:
  serve    Python 1.0 as a service: answers (1 ms), as py-pricing-v1.0
  canary   Java 1.1 as a service, for 10% of calls: NO ANSWER: cannot connect (nothing answered the connection)
  serve    catalogue 0.1 inside the app: nothing to ask, it runs with the app
  serve    inventory 0.1 inside the app: nothing to ask, it runs with the app
  serve    governor 0.1 inside the app: nothing to ask, it runs with the app

Where each version stands (a service counts as running only while it answers and says which version it is):
  Python 1.0 at http://py-pricing:8000: confirmed since 2027-01-02 16:39:28
  Java 1.1 at http://java-pricing:8080: lost since 2027-01-02 16:40:13, cannot connect (nothing answered the connection)
  catalogue 0.1 at http://catalogue:8080: ended since 2027-01-02 16:39:59, stopped on purpose: nothing is sent there any more
  inventory 0.1 at http://inventory:8080: ended since 2027-01-02 16:40:00, stopped on purpose: nothing is sent there any more
  governor 0.1 at http://governor:8080: ended since 2027-01-02 16:40:00, stopped on purpose: nothing is sent there any more
...
Not ready because:
  - Java 1.1 (canary, http://java-pricing:8080) isn't answering its health check: cannot connect (nothing answered the connection)
```

```bash
./demo propose
```

```text
Waiting: the governor won't propose yet
  - Java 1.1 (canary, http://java-pricing:8080) isn't answering its health check: unreachable: connection refused or host not found
```

The inventory calls Java 1.1 *lost*, because nobody said it would stop. The catalogue, inventory and governor services have *ended*, because `./demo` told the inventory before it stopped them.

The governor won't move anything while the system isn't ready. `docker compose start java-pricing` brings Java back, and it is confirmed again within a few seconds.

**Approve a proposal after the system has moved on.** Get a proposal, apply a table by hand, and then approve the old proposal:

```bash
./demo traffic --requests 1500
```

```bash
./demo propose
```

```bash
./demo apply addresses/stage-2.yaml
```

```bash
./demo approve
```

```text
Not applied: the address table has changed since this proposal was made (it was number 7, and is now number 8). Ask for a new one.
```

**Change a rule while it's running.** The rules are read on every proposal. Go back to step 1b with fresh evidence, then raise the main gate from 1,000 to 5,000 matches. Docker can take a second or two to pass the edited file on:

```bash
./demo step 1b
```

```bash
./demo traffic
```

```bash
sed -i.bak 's/gate: 1000$/gate: 5000/' governor-rules.yaml
```

```bash
./demo propose
```

```text
Waiting: the governor won't propose yet
  - 5000 answers in a row have to match before the next move. So far 1200 have (rule shadow-to-canary)
```

Put it back with `mv governor-rules.yaml.bak governor-rules.yaml` (or `git checkout governor-rules.yaml`). The catalogue is read the same way, on every look: you can add a change at the end of the running copy, `.run/records/catalogue.yaml`. But a running catalogue refuses an edit that changes or removes an earlier one (`./demo down` starts again from `catalogue.yaml`).

**Ask the running app for code it doesn't have.** Go to step 3b and push the step 4 table by hand:

```bash
./demo step 3b
```

```bash
./demo apply addresses/stage-4.yaml
```

```text
The app refused the table, and nothing has changed:
  Java 1.1 can't run inside the app: this build of the app doesn't have the pricing module in it. ./demo step 4 rebuilds the app with it (-PfoldIn=true).
Address table 10 is still in use:
  serves: Java 1.1 as a service
```

It keeps serving with the table it had.

**Ask for the kind you need.** `./demo quote` goes wherever the address table says. A caller can also say what it needs, and be told where to go. A part called the *Concierge* does this: like the one in a hotel, it knows what is available and gives directions, and the caller then goes there itself. Bring Python in first, and then let Java take over:

```bash
./demo step 2
```

```bash
./demo step 3
```

Java answers everyone now. Suppose one caller still needs Python:

```bash
./demo ask python 100
```

```text
Asked for: pkg:amorphic/pricing-calc?lang=python

Use Python 1.0 as a service, at http://py-pricing:8000
  why: it is the only one running that meets the request

Why not the others:
  Java 1.0 isn't Python
  Java 1.1 is the one serving now, but isn't Python
  Java 1.2 isn't Python

The app went there itself: 100 GBP is 125.00 USD, from Python 1.0.
This call isn't counted as evidence.
```

The first line is the request, written as an address that says only what matters to the caller. Python can still be had because it has served before and is still running. Java 1.1 at step 2 was different: it was on trial, so asking for Java there gets a no.

Now switch Python off, and ask again:

```bash
./demo step 3b
```

```bash
./demo ask python 100
```

```text
Asked for: pkg:amorphic/pricing-calc?lang=python

No: nothing that can be used now is what was asked for

Why not each one:
  Python 1.0 isn't running: stopped on purpose: nothing is sent there any more
  Java 1.0 isn't Python
  Java 1.1 is the one serving now, but isn't Python
  Java 1.2 isn't Python
```

It says no, and why, instead of quietly giving you Java. Each answer is kept in `.run/records/concierge.jsonl`, so before an old version is switched off you can see who still asks for it.

## Part 5: Story 2, a cheaper way to value an account

The first story ends with one Java app. This one starts there: the system finds a cheaper way to do one of its jobs, and shows that it is right in the same way before anyone is given its answer. It is `./demo tour shortcut`, done by hand. Start from step 4:

```bash
./demo down
./demo step 4
```

**The cost.** The account report's recipe was written by hand: load what the account holds, convert each holding not already in the report's currency with a call of its own, add them up. The pension fund, `A-2002`, holds 20 things, 17 of them not in dollars:

```bash
./demo report A-2002 | jq -c '{total, outcome, calls: ([.positions[] | select(.convertedBy != null)] | length)}'
```

```text
{"total":"978425.67","outcome":"pkg:outcome/account-value@1.0","calls":17}
```

That is 17 conversion calls, plus loading the positions and adding them up: 19 calls for one report, and more as the account grows.

**The planner** is the part of the system that works out a recipe of its own. When the module came inside the app, the team added a batch converter beside it, `batch-convert`: one call converts a whole list, each amount rounded on its own exactly as a single conversion would be. Every step in the catalogue says what it needs and what it gives, which is called its **contract**. This one has a contract too, which says that it rounds as the pricing does (`rounded-half-even`), but no recipe uses it. Ask the planner for an account's value:

```bash
./demo plan account-value
```

```text
Planning account-value, from the steps the catalogue lists (change 39) and what is running now:
  starts from:  account, currency (target)
  has to give:  amount (total)
  running now:  batch-convert 1.0, catalogue 0.1, governor 0.1, inventory 0.1, positions 1.0, pricing-calc 1.1 (java), sum 1.0

The plan has 3 steps (pkg:plan/account-value?hash=17a9f53f753d…):
  1. positions 1.0
  2. batch-convert 1.0
  3. sum 1.0

Added to the workshop as the recipe account-value@1.1 (the workshop is now at change 3). Who may see it: private to planner.
What each step is sent:
  positions (any positions 1.*): account = input.account
  batch-convert (any batch-convert 1.*): amounts = positions.positions, to = input.currency
  sum (any sum 1.*): amounts = batch-convert.amounts, currency = batch-convert.currency
```

Three calls, however many holdings an account has. A step takes "any positions 1.*", so a later 1.1 could take its place without a new recipe. The recipe goes into the workshop (`demos/pricing/run/workshop.yaml`), a private catalogue where new work is tried. Your reports still come from the recipe in the main catalogue, which is called the published one. Ask again and the planner finds the same plan and adds nothing.

Before the module came inside, the planner found no plan. At step 3b it says:

```text
No plan.
  No step in the catalogue gives: currency (source)
  In the catalogue but not running, and would make a plan: batch-convert 1.0
```

`pricing-calc` converts one amount and needs to be told which currency it is in; the planner holds a list of positions, not one amount with its currency, so it can't use it (the hand-written recipe gets round this by running the step once per holding, which the planner can't yet do). `batch-convert` would make a plan, but it only works with the module inside the app, so it isn't running yet.

**In shadow.** Send some quotes so the governor has evidence (it needs 100 calls served before it will say anything), then ask it:

```bash
./demo traffic --requests 100
./demo propose
./demo approve g1-shadow-new-recipe-account-value
```

```text
Proposal g1-shadow-new-recipe-account-value
  why:       The planner has made a new recipe. Run it beside the one in use and compare the results. Nobody is given its answer yet.
  rule:      shadow-new-recipe

Proposed change to the workshop:
  run account-value@1.1 beside account-value@1.0 on every request, and only compare it (it moves to stage shadow in the workshop)
  It adds one change to the catalogue, setting account-value@1.1's visibility.
...
Done. This is change 4 in the workshop:
  run account-value@1.1 beside account-value@1.0 on every request, and only compare it (it moves to stage shadow in the workshop)
```

Now every report is valued twice: you get the published recipe's total, and the planner's recipe runs in the background on the same request. Value each account 60 times, then look at the inventory:

```bash
for i in $(seq 60); do ./demo report A-2002 >/dev/null; ./demo report A-1001 >/dev/null; done
./demo inventory | grep 'compared with account-value'
```

```text
  account-value@1.0 compared with account-value@1.1: 120 results, 0 differed; calls for each, on average: 11.5 and 3.0
```

Every total matched, and the planner's recipe made 3 calls a report against 11.5 on average across the two accounts (19 for the pension fund, 4 for the sample account). `/evidence` has the same under `outcomes[].cost`, with the milliseconds too. Time isn't the measure here: every call is inside the app and takes almost no time, and the planner's recipe runs in the background just after yours, so its time isn't a fair comparison. The call count is exact, and it is what would cost time and money if a step ran as a service.

**Put into use.** With 100 matching totals and no more calls, the governor proposes publishing it:

```bash
./demo propose
./demo approve g1-publish-recipe-account-value
```

```text
Proposal g1-publish-recipe-account-value
  why:       The planner's recipe has given the same result enough times, and makes no more calls. Put it into use.
  evidence:  120 results from account-value@1.1 matched account-value@1.0's, and none differed (100 are needed); account-value@1.1 made 3.0 calls a run, account-value@1.0 11.5 calls a run
  rule:      publish-recipe
```

A recipe whose totals differed would be held (`hold-recipe-on-mismatch`), and so would one that made more calls, however well it matched (`hold-costlier-recipe`). Once approved, it values every account:

```bash
./demo report A-2002 | jq -c '{total, outcome, positions: [.positions[0,6] | {name, value, convertedBy}]}'
```

```text
{"total":"978425.67","outcome":"pkg:outcome/account-value@1.1","positions":[{"name":"Shares in a UK bank","value":"53181.49","convertedBy":"pkg:amorphic/batch-convert@1.0?lang=java"},{"name":"US shares","value":"28240.04","convertedBy":null}]}
```

The same total, from 3 calls. The app's code didn't change: it asks for `account-value@1.*`, and the catalogue now answers with 1.1. `./demo decisions` ends with both approvals. This is the tour's run, where nobody was asked:

```text
  2027-01-02 16:51:33  the tour approved g1-shadow-new-recipe-account-value (rule shadow-new-recipe)
      why:       The planner has made a new recipe. Run it beside the one in use and compare the results. Nobody is given its answer yet.
      result:    the workshop at change 4
  2027-01-02 16:51:37  the tour approved g1-publish-recipe-account-value (rule publish-recipe)
      why:       The planner's recipe has given the same result enough times, and makes no more calls. Put it into use.
      evidence:  217 results from account-value@1.1 matched account-value@1.0's, and none differed (100 are needed); account-value@1.1 made 3.0 calls a run, account-value@1.0 11.5 calls a run
      result:    the published catalogue at change 40
```

The planner can plan a quote too (`./demo plan quote`), but its plan is one call to `pricing-calc`, the same as the published recipe, so there is nothing to gain by publishing it. The workshop's other entry, `pricing-calc@1.2`, is planned and not built, which is why the inventory lists it as "planned, not built yet". To widen a workshop recipe by hand before step 4, while the governor is still busy with `pricing-calc`: `./demo widen account-value@1.1 shadow`.

## Clean up

```bash
./demo down
```

This stops every container and forgets the active step. The built images stay, so the next run starts quickly.

## If something goes wrong

- **A port is already in use.** Stop whatever uses 8080, 8000 or 8090 (and 8100 or 8110 for Part 3), or run `./demo down` if it's an old demo run.
- **"git tag 'pricing-calc-java/v1.0' not found".** Fetch the tags: `git fetch --tags`.
- **"app did not become healthy".** Look at `./demo logs app`. On a first run, a slow image build can also cause this; run the same command again.
- **The governor keeps waiting.** It says why. Usually the table is new and needs traffic (`./demo traffic`), or a canary gate needs more compared calls (use `--requests 1500` or `2500`).
- **Anything else.** `./demo status` shows the active step, its table and the running containers.

## Where next

- [The deep dive](deep-dive.md): why each step works, in plain words.
- [The plan](../../../docs/history/amorphic-mlp-plan.md): how it was built, and why.
- [The demo in detail](details.md): every command and setting, with more captured runs.
- [Moving the work](article.md) and [The Governor](../../../docs/articles/the-governor.md): the wider argument.
- Run the tests yourself, from the repository root: `./gradlew build` (Java 21) and `cd demos/pricing/services/python && uv run pytest`.
