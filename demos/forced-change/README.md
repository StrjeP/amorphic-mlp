# Forced change demo: patched by Friday

Shows how AI can help to patch a vulnerable library across many services, with changes that are deterministic and repeatable. You review one short set of rules that the AI wrote, and not a change for each service. Leads to an audit that makes every change again, and gets the same build, byte for byte.

You are in charge of a shop's six small services. They all work, and nobody wants to touch them. On Monday a notice arrives: a piece of software that others are built from, called a **library**, has a security hole. Everything that contains it must be patched by Friday. Waiting isn't safe, because the old version is the danger.

The shop, the library and the notice are invented. The AI's work is real, but was recorded beforehand, so running it costs nothing.

**If you start here:** a patched service first runs beside the old one, and customers get the old one's answers until enough of them match. [The pricing demo](../pricing/README.md#1-moving-the-work) shows this with a single job.

The four stories are best read in order, but each tour runs by itself.

## 1. Written once

*Read one change, and use it everywhere.*

The fixed library has new names for some of the things it does, so each service's own code must change too. An AI writes that change once, as two rules that you can read in a minute. Nothing can use them until you approve them.

Then ordinary software applies the rules to each service. A patched service must still give the same answers as the old one on at least 100 requests, however close Friday is.

```bash
./forced-change-demo tour
```

You need Java 21, curl and jq. The tour takes about two minutes, and a minute or two more the first time, while it builds. When you have finished, `./forced-change-demo down` clears up.

## 2. Caught on Thursday

*A fault found in one service is looked for in all of them.*

The patched `returns` has passed every test. Then it refuses a customer whom the old one allows:

```text
    The receipt says     02/03/2027
    Today is             4 March 2027
    The old one says     allowed
    The patched one      refused
```

The old library reads that date as 2 March, and the fixed one as 3 February. Customers were still getting the old one's answers, so nobody was turned away. The rules are corrected once and run on every service again. That finds the same fault in one that has been in use since Wednesday.

```bash
./forced-change-demo tour caught
```

## 3. The one you can't patch

*A risk can be accepted, but only by a person, and only until a date.*

In the last service, the library is hidden inside something bought from a supplier, who has no fix. You can go back to an older version, turn the service off, or leave it running and accept the risk. The system says what each would cost, and you choose.

If you accept the risk, your name and a date go on record. When the date passes, you are asked again.

```bash
./forced-change-demo tour friday
```

## 4. Can you show it?

*A change that can be made again can be checked.*

A year later, somebody asks what the AI changed. So the same rules are run on the original code again, and every result is exactly the same as it was that week. Then somebody alters one word in the recorded rules, and the check says which services no longer match.

```bash
./forced-change-demo tour show
```

Stories 2, 3 and 4 take about two minutes each.

## What it does and doesn't save

This way used more of the AI's work than changing each service separately would have. What you get for it is one change that can be read, corrected once for every service, and checked by anyone.

## Go further

- [The stories in full](docs/stories.md)
- [The deep dive](docs/deep-dive.md): why each step works
- **The larger ideas:** [the article](docs/article.md)
- **Do each step yourself:** [the guide](docs/guide.md), about 25 minutes
- [The details](docs/details.md): every command and file
- [The map](../../docs/README.md): this is the last of the five demos, and the map says what else there is to read
