# Forced change demo: patched by Friday

In the other demos, waiting is safe. If the evidence isn't there, the old version carries on. Here the old version is the danger, and there is a date.

You are in charge of a shop's six small services. They all work, and nobody wants to touch them. On Monday a notice arrives: a piece of software that others are built from, called a **library**, has a security hole. Everything that contains it must be patched by Friday.

No AI is called when you run it, and nothing is spent. The shop, the library and the notice are invented. The AI's work is real, and was recorded beforehand.

## Written once

*Read one change, and use it everywhere.*

### What it shows

- **The AI writes the change once.** You read one short set of rules, and not a separate change for every service.
- **Ordinary software applies it.** The same rules on the same code give the same result every time.
- **A close date doesn't lower the bar.** Each patched service must still show that it gives the right answers.

### The set-up

The fixed library has new names for some of the things it does, so each service's own code must change too. An AI could change them one at a time. You would then have several changes to read, and if you asked again you might get different ones.

### What happens

1. **Every service says what is inside it.** Five of the six contain the library. In one, it's hidden inside something bought from a supplier.
2. **The AI writes two rules.** What was called one thing is now called another. You can read them in a minute, and nothing can use them until you approve them.
3. **Ordinary software applies them to the first service.** The patched one is sent every request that the old one gets, and customers see only the old one's answers. After 120 requests, none is different, so you let it take over.
4. **The same rules patch a second service,** though somebody else wrote it in another way.
5. **It's only Wednesday, but it has had just 40 requests.** It needs 100, and the date doesn't change that. So its earlier requests are sent again to both, which makes 120. None is different, and it takes over.

```bash
./forced-change-demo tour
```

You need Java 21, curl and jq. The tour takes about two minutes, and a minute or two more the first time, while it builds. When you have finished, `./forced-change-demo down` clears up.

**Why does each step work?** [The deep dive](docs/deep-dive.md) explains.

## The rest of the week

The rules have a fault that nobody has seen yet.

1. **Caught on Thursday.** One patched service disagrees with the old one, before any customer has had its answer.
2. **One correction, every service.** The rules are put right and run again everywhere. That finds the same fault in a service already in use.
3. **The one you can't patch.** The supplier has no fix, and it is Friday. You choose between three ways out.
4. **Can you show what was done?** Every change is made again from the records, and each gives exactly the same result.

```bash
./forced-change-demo tour week
```

This tells the whole week, starting again from Monday. It takes about seven minutes, and asks you two questions.

### The moment that matters

On Thursday, the patched `returns` service disagrees with the old one. This is from a real run. The service decides whether something may be returned, within 28 days:

```text
    The receipt says     02/03/2027
    Today is             4 March 2027
    The old build says   allowed
    The patched build    refused
```

The old library reads that date as 2 March. The fixed one reads it as 3 February, and its release notes don't say so. The patched service had passed every test it was given. Comparing the two on real requests found the fault, while customers were still getting the old one's answers.

Because the change was written once, it is also corrected once:

![The corrected rules, run over four services: two are unchanged, and two are different, one of them already in use](docs/images/one-catch.svg)

In the picture, a **rewrite** is the set of rules the AI wrote, and a **build** is a service made ready to run.

## Go further

- **The larger ideas:** [the article](docs/article.md)
- **Do each step yourself:** [the guide](docs/guide.md), about 25 minutes
- [The details](docs/details.md): every command and file
- [The map](../../docs/README.md): this is the last of the five demos, and the map says what else there is to read
