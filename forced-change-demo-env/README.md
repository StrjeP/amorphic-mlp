# Patched by Friday: the forced change demo

You are in charge of a shop's six small services. They all work, and nobody wants to touch them. On Monday morning a notice arrives: a piece of software that others are built from, a **library**, has a security hole. Everything that contains it must be patched by Friday.

The fixed library works a little differently, so each service's own code has to change too. An AI could change them one at a time. You would then have several separate changes to read, and if you asked again you might get different ones. You want to be able to show, long afterwards, exactly what was changed and why.

## Run it

You need Java 21, curl and jq. From the top of the repository:

```bash
./forced-change-demo tour
```

It takes about seven minutes, and a minute or two more the first time, while it builds. You approve each change with Enter, and it asks you two questions.

**No AI is called, and nothing is spent.** The shop, the library and the notice are invented. The AI's work is real, and was recorded beforehand.

To stop it and clear up:

```bash
./forced-change-demo down
```

## What you will see

1. **Where is it?** Every service says what it is built from. Five of the six contain the library, one of them hidden inside a supplier's.
2. **A plan for the week,** worked out from what each step would cost.
3. **Written once.** The AI writes the change as a short set of rules that a person can read in a minute. Ordinary software applies them.
4. **Used again.** The same rules patch a service that somebody else wrote in another way.
5. **The quiet one.** A service with few requests is tested on its earlier ones, so it needn't wait weeks.
6. **Caught.** One patched service disagrees with the old one, before any customer has had its answer.
7. **One correction, every service.** The rules are put right and run again everywhere. That finds the same fault in a service already in use.
8. **The one you can't patch.** The supplier has no fix, and it is Friday. You choose between three ways out.
9. **Can you show what was done?** Every change is made again from the records, and each gives exactly the same result.

## The moment that matters

This is step 6, from a real run. The service decides whether something may be returned, within 28 days:

```text
    The receipt says     02/03/2027
    Today is             4 March 2027
    The old build says   allowed
    The patched build    refused
```

The old library reads that date as 2 March. The fixed one reads it as 3 February, and its release notes don't say so. The patched service had passed every test it was given. Comparing the two on real requests found the fault, while customers were still getting the old one's answers.

Because the change was written once, it is also corrected once:

![The corrected rules, run over four services: two are unchanged, and two are different, one of them already in use](../docs/articles/images/forced/one-catch.svg)

In the picture, a **rewrite** is the set of rules the AI wrote, and a **build** is a service made ready to run.

## Who decides

You do. You read the rules and approve them by name before they are used anywhere, and a corrected version needs approving again. Each patched service then has to match the old one on at least 100 requests before you are asked to let it take over. If you choose to live with a risk, you say until when, and once that day has passed the system asks you again.

## What it does and doesn't save

This way used more of the AI's work than changing each service separately would have. What you get for it is one change that can be read, corrected once for every service, and checked by anyone.

## Worth knowing

| Command | What it does |
|---|---|
| `./forced-change-demo tour` | The whole story |
| `./forced-change-demo rewrite show` | The rules the AI wrote. Add a service's name to see the lines they changed |
| `./forced-change-demo audit` | Makes every change again, and checks each gives the same result |
| `./forced-change-demo took` | When each service was patched, who approved it, and what the AI's work cost |
| `./forced-change-demo help` | Every command |

Try `audit` before you run `down`, which clears the records.

## Where next

- **Why it works this way:** [the article](../docs/articles/patched-by-friday.md)
- **Do each step yourself:** [the guide](../docs/forced-change-guide.md), about 25 minutes
- **Every command and file:** [the demo in detail](DETAILS.md)
- **Every document, and who it is for:** [the map](../docs/README.md)
