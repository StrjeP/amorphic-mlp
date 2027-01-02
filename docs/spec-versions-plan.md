# Versions of the Spec: Plan

**Status: agreed in outline,** 2 January 2027. All four steps are built. What the user has decided is marked, including [four questions](#settled) that were open in the draft. The rest are suggestions.

## Why

The first demo is to be told as two stories. In the first, you ask for the pricing to be moved from Python to Java, and it has to do the same job. On the way, the comparison finds that the specification (the **spec**) didn't say enough, so the spec gets better too.

Before step 1, the demo had nowhere to put a spec. Each implementation carried a copy of its contract, which says what it needs and what it gives. On 2 January the rounding rule was added to those copies, Python 1.0's included. That read as if 1.0 had always had the rule, and hid the improvement.

This takes up an idea from 9 December 2026: [a build earns the specification versions it realises](history/walking-skeleton-plan.md#future-stories).

## The model

*Decided by the user, 2 January 2027, except where it says otherwise.*

- **The spec has versions of its own.** `pricing-calc@1.0` says that an amount is converted. `pricing-calc@1.1` adds how half a penny is rounded.
- **A build says which versions of the spec it meets,** and it may meet several. Python was written for 1.0, and it meets 1.1 as well, because it always rounded that way.
- **A version of the spec with a known problem is deprecated,** and names the one to use instead.
- **A build shows that it meets a version by passing that version's test cases.** *Suggested.* Agreeing with another build isn't proof, because both could be wrong.

| | Passes 1.0's 11 cases | Passes 1.1's 12 cases | So it meets |
|---|---|---|---|
| Python | Yes | Yes | 1.0 and 1.1 |
| Java, as first written | Yes | No, it gets 732.98 wrong | 1.0 only |
| Java, fixed | Yes | Yes | 1.0 and 1.1 |

### What deprecated means

*The word is the user's. What it does is suggested.*

| State of the spec | What is running | Anything new |
|---|---|---|
| In use | Carries on | May be chosen |
| **Deprecated** | Carries on | Isn't chosen if this is the only version it meets |
| Withdrawn | Has to be replaced | Refused |

Nobody sets a date. Once every build in use meets a later version, nothing needs the old one, and the system can propose withdrawing it. A person approves.

## How story 1 goes

1. You ask for the pricing to be in Java. The spec is at 1.0.
2. Java passes all of 1.0's cases, and is compared with Python on real requests.
3. They differ on 732.98 pounds. The system shows both answers, and that no case covers it.
4. **A person says which answer is right.** Python is the one in use, but that doesn't make it right.
5. The team publishes 1.1, with the rule and the new case. 1.0 is deprecated.
6. Python passes 1.1's cases without a line being changed. The first Java doesn't, so it can't go any further.
7. Java is fixed, passes, is compared again, and takes over in steps, as it does now.

You end with the same prices in a new place, and a spec that is harder to get wrong.

## What was there already

*Before step 1.*

| | What there was | What was missing |
|---|---|---|
| **An entry for a spec** | The catalogue accepted `pricing-calc@1.1`, with no language | It treated it as something that could be called. Tried on a copy: a request for any `1.*` chose the spec itself, which nothing can answer |
| **Later versions keep earlier contracts** | Checked each time the catalogue is read | Nothing |
| **Test cases and their results** | The agent demo's are addressed (`pkg:evals/…`), and each run is recorded for the instance that answered ([spec 06](specs/06-eval-runs-and-the-gate.md)) | The pricing cases are a file that only the builds' own tests read |
| **What a build meets** | An instance names one address that it realises, and the app checks it against what answers | Room for several versions, each with its evidence |
| **States** | Withdrawn and planned | Deprecated |

## Steps

Each one works by itself, and is its own pull request.

1. **The spec gets its own entries.** *Built, 2 January 2027 ([spec 05](specs/05-catalogue.md), section 52).* The contract moves to `pricing-calc@1.0` and `@1.1`, and each implementation uses the one for its version. The rounding rule leaves 1.0. A spec is never chosen to answer a request. An implementation may still carry its own contract, so the other demos don't change.
2. **Deprecated.** *Built, 2 January 2027 ([spec 05](specs/05-catalogue.md), section 53).* A new state, with the reason and what to use instead. Asking for the version by its exact number still works, with a warning. The inventory shows the state, and the governor won't bring in a build that meets nothing else. The governor's rule called `deprecate` only switches off a version that is no longer needed, so it becomes `retire-shadow`.
3. **A build shows what it meets.** *Built, 2 January 2027 ([spec 05](specs/05-catalogue.md), section 54).* The system sends a version's cases to a running build, and records the results. The inventory then says, for example, "meets 1.0 and 1.1". Python needs no change, because it is only asked for prices.
4. **The story uses it.** *Built, 2 January 2027 ([spec 05](specs/05-catalogue.md), section 55).* 1.1 is published during the tour, and not there from the start. Before a build answers any customer, it has to pass the cases of the newest version and match on real requests. When nothing needs 1.0, the system proposes withdrawing it. The pages are captured again. The system looks at withdrawing 1.0 when there is nothing else left to do, so in the tour that is the end of act 2.

Specs 01, 03 and 05 change with the steps that touch them, and the glossary gains *deprecated*.

## Settled

*Agreed by the user, 2 January 2027.*

1. **What 1.0 says about rounding:** only "rounded to 2 decimal places", which is how such gaps usually look. Its description used to mention the rule, though nothing checked it. The rule arrives with 1.1.
2. **Why move to Java, if Python meets 1.1 too:** because you asked for it. Your instruction, "the pricing should be in Java", is recorded, and each proposal quotes it. Until step 4, the governor proposed Java because 1.1 is newer than 1.0, which isn't a good reason.
3. **Python doesn't get a new name.** It stays `pricing-calc@1.0?lang=python`, the version it was written for, and what it meets is a record about it. Somebody who asks for exactly `1.1` in Python is told no for now.
4. **Who writes the new case:** the system offers the request that differed as a case, and a person gives the right answer and publishes 1.1.

## Not in this plan

- **Splitting the tour and its pages in two.** *Done after this, 2 January 2027:* `./pricing-demo tour` and `./pricing-demo tour shortcut`.
- **The system noticing a new part by itself,** which is for story 2. It comes after this.
- **Patched builds.** A build patched with a new library should show again what it meets. That needs each build to be known by its hash.
- **Sending a request to any build that meets the version asked for,** whatever it is called.
