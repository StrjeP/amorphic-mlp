# Spec 07: The Concierge

**Status:** pass 1, settled 23 December 2026. Drafted by Claude from the user's request and the notes below, then settled with the user; the decisions are listed at the end. **The inventory's part (section 5) is built. So is the Concierge (sections 3, 4, 6 and 8), and the pricing demo uses it.**

**Sources:** the Directory, Composer and Concierge notes. Builds on [spec 01](01-consistent-addressing.md) (addresses, best match), [spec 02](02-envelope-and-uniform-access.md) (how a version is called), [spec 03](03-topology.md) (who answered) and [spec 05](05-catalogue.md) (the catalogue). The example is a kitchen, as in the framework's tests.

---

## 1. Purpose

Ask a hotel's concierge for a play tonight, and they don't perform it. They know what is on and what still has seats, and they tell you which door to go to.

A program that needs something done should be able to ask in the same way: "I need bread baked, in a gas oven". Today it has to know which version to call and where that version runs, or leave the choice to a table that treats every caller alike. When either changes, somebody has to change the program or the table.

The Concierge stands between the two. A caller says what it needs. The Concierge answers with the best version that is running now, where it is, and why it was chosen. The caller then calls that version itself.

## 2. Terms

These are in [the glossary](../terminology.md) too.

| Term | Meaning |
|---|---|
| **Request** | What a caller needs, with its constraints, and who is asking. |
| **Constraint** | Something the answer must meet: a version, a range of versions, or a quality such as the language. |
| **Preference** | How to choose when several versions meet the constraints. |
| **Directions** | The Concierge's answer: which version, where it is, how to call it, and why. |
| **Binding** | The link between one version and the address where it is reached. |
| **Template** | An expectation written once for a technology, and used each time something of that technology is deployed or lost. |
| **On trial** | Said of a version the address table has only as a shadow or a canary, and that has never been the serving one. |

## 3. The request

Constraints are written in the address, which can already say them:

| The caller wants | It asks for |
|---|---|
| Whatever is best | `pkg:kitchen/bake` |
| A gas oven | `pkg:kitchen/bake?oven=gas` |
| Any 1.x version | `pkg:kitchen/bake@1.*` |
| Exactly the old one | `pkg:kitchen/bake@1.0?oven=gas` |

The request also says who is asking, because two callers may be allowed different things.

**It may say how the caller will ask,** too: over REST, or with an envelope (spec 02). This is kept out of the address, because it says nothing about what does the work ([spec 09](09-answers-made-of-parts.md), section 3).

**It may say where the caller is, and where the answer has to be.** Both are places (spec 10, section 8), and they aren't the same kind of thing:

| It says | It means | Example |
|---|---|---|
| **Near** | A preference. The nearest is chosen, and one further away will do | I am in London, or I am `pkg:instance/waiter` |
| **Only** | A constraint. Anywhere else won't do | Only in France |

These are kept out of the address for the same reason: where something runs is never part of what it is.

**There is no word for "legacy".** Which version is the old one changes with every release, so a caller that depends on an old version names it, or a range that contains it.

**How far the system may go** is part of the request too, in one of four words: *single*, *running*, *known* or *new* ([spec 09](09-answers-made-of-parts.md), section 4). The Concierge keeps it with its answer, and says in a no which word would lead to something. It never goes any further itself.

## 4. Choosing

The Concierge leaves out every version that:

1. doesn't meet the constraints;
2. the caller may not have (its visibility, spec 01);
3. has no **confirmed** binding (section 5);
4. is on trial, or runs but has never been put into use;
5. is withdrawn, unless the caller asked for exactly that version. It then comes with a warning;
6. isn't in the place that the caller said it had to be in, or runs where nobody knows;
7. can't be asked in the way the caller said, if it said. One inside the program can't be asked across the network at all.

If the version now serving is among those left, it is the best. Otherwise the best is the highest version left that isn't **deprecated**, and then the highest of those that are ([spec 05](05-catalogue.md), section 53). One that is deprecated always comes with a warning, which says what to use instead. One that was shown to meet a version that isn't deprecated doesn't count as deprecated (section 54 there).

**The best is not the newest.** The newest version may still be earning its place. If the Concierge handed it out, callers would reach it before anybody had approved it, and the governor would be bypassed.

**A version is judged where it runs.** The same version may serve as a service, and be on trial inside the app. The directions lead to where it serves, or has served before.

**The same version may run in several places.** Which version is best is settled first, and then which instance of it:

- **The nearest,** if the caller said where it is. Two are near if they share a place of a kind that means being close, such as a zone or a city. The smaller that place, the nearer they are. A newer or older version is never chosen because it is near.
- **If two are equally near, or the caller didn't say,** the one that the address table names, as before.
- **One that nobody knows the place of** can still be offered to a caller who would like something near. It comes after those known to be near.
- **A place that nobody has heard of is said to be one.** It is most likely a mistake. Asked for with *only*, the answer is no; with *near*, there is a warning.

**Another instance of the serving version needs no approval of its own.** The address table names one web address for each version. If that is the kitchen in London, the one in Paris has never been named, and by the rule above it would never be offered. But the version was approved, and somebody declared that it should run in Paris too. So a declared instance counts as serving if its version serves elsewhere across the network, and as having served if its version has. One that is on trial where it runs doesn't, and nor does one that nobody declared. *(Added 24 December 2026.)*

**An old version is a good answer to the right question.** It stays available for as long as it runs. Only a caller whose constraints lead there is sent to it.

## 5. When a binding may be used

The same address is often used again: version 1.1 is deployed where 1.0 was. For a while, the version the table names and the version that answers are not the same. That is normal during a deployment, and a fault if it lasts.

The app checks a binding when a new table is applied, and not again until the next one. A later deployment to the same address changes who answers. So the inventory follows each binding.

So each binding has a state, for one version at one address:

| State | Meaning | May callers be sent there? |
|---|---|---|
| **Expected** | It is being deployed, and hasn't answered as itself yet | No |
| **Confirmed** | It answers, is healthy, and says it is this version | Yes |
| **Lost** | It was confirmed, and has stopped answering | No, until it answers again as itself |
| **Failed** | The time its expectation allowed, to start or to come back, has passed | No. What happens next is in its template |
| **Ended** | Another version was confirmed at this address, or it was stopped on purpose | No. It stays on record |

A deployment of 1.1 over 1.0 goes like this:

| What happens | 1.0 at this address | 1.1 at this address |
|---|---|---|
| Before | confirmed | |
| The deployment starts | confirmed | expected |
| Nothing answers while it restarts | lost | expected |
| 1.1 answers as itself | ended | confirmed |
| *Or 1.0 is still answering when time runs out* | confirmed | failed |

- **Only what is seen moves a binding to confirmed:** a version saying who it is, when asked or in a reply. Starting a deployment is not evidence that it worked.
- **The state is about what is there. The table is about what should be.** The state never changes the table: that stays with the governor and a person. Where the two differ, the difference is reported.
- **At most one version is confirmed at an address.**
- **A loss that was planned is not a fault.** A version may be moving to another address, or be switched off. The inventory is told beforehand, and the binding is then ended, not lost.
- **No state is final.** Deploying a version again makes it expected again, so going back to 1.0 follows the same path. One that answers as itself after its time ran out is confirmed all the same: it is there.
- **One being replaced is not asked to come back.** While 1.1 is being deployed, 1.0 may be lost, but its time doesn't run. If the deployment fails or is called off, it runs from then.
- **Once we are told that a version is being stopped, nobody is sent to it,** though it may answer for a little longer. If it goes, and later answers again, it is confirmed again.
- **Answering isn't enough.** A version that isn't well, or can't say what it is, counts as not answering.
- **Each move is recorded, and none is removed.** The state is read from that record, as an approval's is. So the inventory also begins to remember what was there before.

### How long to wait, and what to do then

The inventory keeps these states. How long to wait is an [expectation](../../framework/expectation/README.md), made from a template, so that different technologies can recover in different ways.

A service in a container may need two minutes to start. A function started on demand should answer in seconds. A module loaded into the app is there at once or not at all, and trying again won't help. One rule for all of them would be wrong for most.

So each technology has a template in the catalogue. A version gets the one for where it runs, unless its entry names another. A template has two parts, because starting and coming back are different:

```yaml
- entry: pkg:template/container-service
  about: { description: A service in a container of its own, runs: remote }
  starting:
    quality: [healthy, right-version]
    deadline: { chase: PT1M, give-up: PT3M }
    unhappy: [try-again, tell-owners, fall-back]
    again: { times: 2 }
  coming-back:
    quality: [healthy, right-version]
    deadline: { chase: PT15S, give-up: PT1M }
    unhappy: [try-again, tell-owners]
    again: { times: 2 }
```

Two are built into every catalogue: this one, and `pkg:template/app-module` for a module loaded into the app, which has 15 seconds and is never tried again. A catalogue may change either, or add its own. At most one is for each way of running (`runs`).

- **A deployment opens an expectation** from the `starting` part, and losing a confirmed version opens one from `coming-back`. The binding is confirmed when the expectation is met, and failed when it is not met.
- **The terms are fixed when it opens.** Changing a template affects the next deployment, not one already under way.
- **Trying again comes first, and has a limit.** While tries are left, that is all the template calls for, besides telling the owners. Once they have run out, the rest of the list is done, and a person has the problem.
- **A try is the same version deployed again** where it failed or was lost, with nothing else deployed there since. The count starts again once it answers as itself. So a version that keeps starting and then stopping never reaches the limit, which is still to settle.
- **The inventory watches, and doesn't repair.** It says what the template calls for. Whatever deploys things carries it out.
- **Recovery can't choose who serves.** `try-again` puts back the version that should be there, so it needs no approval, but it has a limit. `fall-back` changes which version serves, so it is a proposal, and a person approves it.

Most of this exists. Expectations already stay open, have two times, are kept as a record that only grows, and take their terms from the catalogue. Two things were added: the template, and the action `try-again` with its limit.

## 6. The directions

They hold:

- the version chosen, and the instance that is running it;
- the recipe it was reached through, if it runs inside something made from a recipe of parts;
- where it is, and how to call it: with an envelope, or through an adapter (spec 02). If it can be called in several ways, they are all given, with the usual one first (spec 05, section 49), and a caller that said how it will ask is told that way. One inside the program has none, since nobody outside can call it;
- why it was chosen, and why each other version was not;
- when the system was last looked at.

For a caller asking for `pkg:kitchen/bake?oven=gas`, in words (this shows what is intended, and is not output):

> Use `bake@1.0`, at the old gas oven. It is the only gas oven running. `bake@1.1` is the one serving now, and is electric.

**No match is an answer too.** It says what was asked for, what there is, and which constraint ruled each one out. Nothing is quietly put in its place. If only the way of asking is wrong, it also says what could be put in front (spec 09, section 5).

**A version can be reached through something in front of it.** 24 December 2026, with spec 09. When a filled recipe has been approved and what it makes is running, a caller who asks in that way is sent there. The answer is still about the version that does the work, and it names the recipe as well.

- **Only if the caller says that it will ask that way,** and accepts more than a *single* thing. One who accepts only that is told that there is something in front of it, and where.
- **What was approved isn't on trial,** although the table doesn't mention it. Two people agreed to it after a test.
- **It belongs to whoever asked for it.** Another caller is sent there only once its owner has agreed (spec 09, section 9). Until then the answer is a no, which says whose it is. If its owner has given it up, whoever is sent there is told, and until when it is kept. A caller with one of their own is sent to that.
- **Nobody is sent to one whose recipe, front or module was withdrawn.** It is left running for its owner to deal with.
- **If two could be used, it is the one from the newer recipe,** which matters for the moment when one takes the place of another.

**Looking isn't asking.** The system itself may need to know what a caller would be told, to see whether a newer module is in use yet. That gives the same answer, and isn't recorded, since nobody was sent anywhere.

**Directions go out of date.** A caller checks that who answers is who it was sent to. If not, or if nobody answers, it asks again.

## 7. What it doesn't do

| | Does |
|---|---|
| **Catalogue** | Knows every version there is |
| **Inventory** | Knows what is running now |
| **Concierge** | Puts the two together for one caller, and chooses |
| **Composer** | Carries out a recipe of several steps |
| **Governor** | Proposes which version should serve |

- **It doesn't carry the call.** Every call going through it would make it slower, and one more thing to break.
- **It doesn't change anything.** It never edits the address table or the catalogue.
- **It doesn't know what is asked for.** It compares addresses, and knows nothing about ovens.

## 8. The record

Each answer is recorded: who asked, for what, and where they were sent. Before an old version is stopped, this shows who has been relying on it.

## 9. What exists, and what is missing

| Needed | Today |
|---|---|
| Constraints in an address | Built: `Address`, `Resolver` |
| Who may have a version | Built: `Visibility`. In the pricing demo every version is open to everyone, so the address table is what shows that one is on trial |
| Who really answers at an address | Built: only a version that has answered as itself counts, and the inventory isn't ready while another answers in its place |
| A binding that follows a deployment | Built, for what runs as a service: the inventory looks every five seconds, keeps the record, and is told what is about to start or stop |
| How long to wait, and what to do then | Built: the catalogue's templates, and `try-again` with its limit, which the pricing demo's script carries out during a deployment. **Missing:** anything that does so for a running service that is lost |
| Old versions that still run | Built: the inventory looks wherever an instance of a version is declared, or where its catalogue entry says it can be reached |
| Choosing by more than the highest version | Built: the Concierge chooses the one serving now, and otherwise the highest |
| Which instance is nearest, and one that has to be in a certain place | Built. The inventory says where each instance is, if a platform tells it. No demo asks for it yet |
| An app that honours the constraints | Built for a caller that asks (`./pricing-demo ask`). `/quote` and the steps of a recipe still go where the address table says |

The changes to the inventory also affect the planner, which no longer plans with a version that isn't there, and can plan with an old one that is.

## 10. The first build

All three are built. The plans say how: [the inventory's](../history/inventory-bindings-plan.md) and [the Concierge's](../history/concierge-plan.md).

1. **The inventory:** the binding's states, two templates (a service in a container, and a module in the app), and the two changes in section 9. This is useful without the rest.
2. **`:concierge`,** a part of the framework: a request in, directions out, with the kitchen as its test and its page.
3. **The pricing demo:** one command that asks for a price from Java or from Python and shows the directions, then the price. When Python has been stopped, asking for it gives a clear no.

The tour stays as it is.

**Left for later:** other preferences (cheapest, quickest), several choices to pick from, passing a request on to another Concierge, signed directions, and using it for the steps of a recipe. Also proposing several parts when no single version meets the request ([what is left](../whats-left.md#waiting) says more). For the inventory: being told by events, with an occasional look to catch what they missed; and a strategy from the governor for each loss, such as a move to a new namespace.

## 11. Decisions

23 December 2026, with the user:

- **It is called the Concierge.** The notes use the name for this job. "Director" was the first idea, but it is close to "Directory", and sounds like something that gives orders.
- **It answers with directions,** and the caller makes the call.
- **The best version is the one serving now,** if it meets the constraints; otherwise the highest that does.
- **A version on trial isn't offered,** and the answer says that it is on trial. Trials stay with the address table, where the evidence is collected.
- **A version that has once served is not on trial,** even if the table now has it only as a shadow, to check its successor. So a caller that still needs it can have it.
- **The inventory looks for versions that have left the table.** Without that, an old version can't be offered.
- **The inventory keeps the bindings' states.** It already asks who is there. It has to be told when a deployment starts, or it would report every deployment as a fault.
- **How long to wait is an expectation, from a template,** so that each technology can recover in its own way.
- **The inventory isn't ready when the wrong version answers,** so the governor waits.
- **It starts as part of the app.** The other parts became services later, once they worked.
- **A recovery may happen without a person only to put back the version that should be there,** a limited number of times. Anything that changes which version serves is proposed, and a person approves it.

**Still to settle:**

- **Evidence.** Calls made from directions don't pass through the app, so they add nothing to the evidence the governor reads. That is acceptable while only a few callers use it, and has to be settled before most do.
- **A version that keeps starting and then stopping.** Its tries are counted afresh each time it answers, so it would never reach the limit. That matters once running services are started again without a person.
