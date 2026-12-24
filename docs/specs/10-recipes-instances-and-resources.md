# Spec 10: What a thing is, how it is made, and what it takes

**Status:** settled, 24 December 2026. Drafted by Claude from a discussion with the user, then settled with the user; the decisions are in section 11. **The four steps in section 10 are built,** in the framework. No demo uses the last one yet.

**Follows on from** [spec 09](09-answers-made-of-parts.md) (answers made of parts), and gives some of its words a clearer meaning. Builds on [spec 01](01-consistent-addressing.md) (versions and instances), [spec 03](03-topology.md) (what a run used), [spec 04](04-composition.md) (recipes) and [spec 05](05-catalogue.md) (the catalogue). The example is a restaurant with a kitchen in London and another in Paris.

---

## 1. Purpose

A restaurant serves the same lasagne in London and in Paris. It is one dish, on one menu, made in two kitchens. Nobody would say that there are two lasagnes on the menu.

The lasagne needs a béchamel sauce. So does the gratin. Neither recipe explains how to make béchamel: each says that it needs some, and there is a recipe for that. And each kitchen has only so many ovens, so somebody has to know which are taken, and for what.

Programs raise the same questions. Which things are the same, and which are different? What is each one made of? What is being held for it, and what would stop if that were taken away?

We answer some of these now, but we have been using a few words for more than one thing. This spec gives each word one meaning. Then it adds what is missing: recipes made of recipes, and what is held for each thing that runs.

## 2. Terms

| Term | Meaning | In the restaurant | In a program |
|---|---|---|---|
| **Version** | What something is | The lasagne on the menu | Java pricing 1.1 |
| **Recipe** | How it is made: what it needs, and how that is brought together | The page in the book | A module, something in front of it, and 512 MB of memory |
| **Ingredient** | One thing a recipe needs | Béchamel | A price, over REST |
| **Instance** | One that exists | The lasagne in the Paris oven | Java pricing 1.1, running in Paris |
| **Place** | Somewhere that things run or are kept, of any size. It is known by its **location**: every step down to it, from the largest | The Paris kitchen, or one oven in it | A region, a cluster, or a namespace in it |
| **Platform** | What runs a place, and shares out the room in it | The kitchen's manager | Kubernetes |
| **Commitment** | What is held for one instance, in one place | One oven shelf until nine o'clock | 512 MB of a cluster's memory |

These are in [the glossary](../terminology.md) too.

## 3. A version says what, and an instance says where

**The same version running in London and in Paris is one version, with two instances.** Where something runs is never part of its version or its name. This has been the rule since spec 01, where a version is a model of car, and an instance is the one parked outside.

**The catalogue didn't quite keep to it.** A version's entry can hold one web address:

```yaml
- entry: pkg:amorphic/pricing-calc@1.0?lang=java
  placement: { locations: [remote], service: { name: java-pricing, url: http://java-pricing:8080 } }
```

That is where one instance is. There is no room for a second.

- **What stays with the version:** whether it *can* run inside a program, as a service, or both.
- **What moves to the instance:** where it is. A declared instance already has a place for this, its **handle** (spec 03, section 5).

**This is built.** Two parts of the framework used to read the address from the version: the inventory, to know where to look, and the governor, to say where a new version should be tried. Both now ask for the instances of the version first.

- **The inventory looks at every declared instance** of a version, and says how each one is. If the kitchen in London closes, the lasagne is still available, because Paris is making it.
- **The governor tries a new version at an instance that answers now.** If none does, it uses the first one declared.
- **An entry written the old way is still read,** when no instance of that version is declared with a handle. Once one is, the address in the entry isn't used.

An inventory has to be given the declared instances. The demos don't do that yet, so they work as they did.

## 4. A recipe never runs

A recipe is a page in a book. What is in the oven is a lasagne, made by following the page. In the same way, what runs is an **instance** that was made from a recipe.

There are two kinds of recipe, and we have been using both without saying so:

| | Like | It gives | It is over when |
|---|---|---|---|
| **A recipe of steps** | Cooking a meal | A result, such as a sales report | The result is there |
| **A recipe of parts** | Fitting out a kitchen | Something that stays, such as a pricing service | Somebody takes it down |

The composer and the planner work with the first kind. Spec 09 is about the second kind.

**Both follow the rules in sections 5 to 7.** They differ in what is kept afterwards. Following a recipe of steps is a **run**, and its topology records what it used. Following a recipe of parts makes an **instance**, which has an owner and holds resources for as long as it exists.

**A plain service has a recipe of parts too,** though nobody has written it down: the program, the Java that runs it, a container and some memory. It only needs writing when somebody has to know it.

## 5. A recipe can use another

**An ingredient can be the result of another recipe.** Lasagne needs béchamel, and béchamel has a recipe.

| Rule | Why |
|---|---|
| **A recipe names what it needs, and not how that is made** | Lasagne asks for béchamel, not for one cook's béchamel. A better one can replace it, and the lasagne's page stays as it is |
| **Each recipe has its own owner, version and tests** | Whoever makes the béchamel answers for it, in every dish |
| **When an ingredient changes, what uses it is tested again** | A good béchamel may still be wrong for this lasagne |
| **A recipe can't need itself, however far down** | It could never be started. The catalogue refuses it |

**An ingredient may be there already.** If there is béchamel in the fridge, nobody has to make more. In the same way, a recipe may use an instance that is running, if its owner agrees to share it. How far to go to find one is the caller's choice, as in spec 09: *accept* means the same for an ingredient as for the whole.

**Which version was used is always known.** A recipe may ask for any béchamel 1. A run records the one that it got, as now. An instance records the ones it was made with, and changes to a newer one only after the tests have passed.

**This is built for recipes of steps** ([spec 04](04-composition.md), section 11). A step can ask for another recipe's result. When a newer recipe for an ingredient is on trial, each dish that uses it is worked out with it too, and compared, before anybody is given it. Three things are still missing:

- **Using one that is there already.** An ingredient is always made again.
- **An owner in a recipe's entry.** The catalogue has nowhere to write it yet.
- **A list of the dishes that haven't tried the new ingredient.** A dish is only tried when somebody asks for it. So a new béchamel could be approved before a dish that is rarely ordered has been tried with it.

## 6. An ingredient can be left open

Some pages in the book are for a whole family of dishes: *a gratin of any vegetable*. The sauce, the cheese and the oven are written down, and one ingredient is left for you to choose.

**That is what wraps a Java module as a REST service.** It is a recipe that says "any Java module", and how to put a REST layer round it. Choose `positions`, and you have a recipe that can be followed.

```yaml
- entry: pkg:recipe/over-rest@1.0
  about: { description: Puts a REST layer in front of a Java module., owner: platform-team }
  needs:
    parts:
      rest-layer: { is: "pkg:kitchen/rest-layer@1.0?lang=java" }
      module: { any: { lang: java } }               # left open: whoever uses the recipe chooses
    room: { memory: 64 MB, processors: 0.25 }       # besides what the module itself needs
```

The catalogue can hold this now, and check what fills the gap ([spec 05](05-catalogue.md), section 51). One that puts a front before a module can be started too ([spec 09](09-answers-made-of-parts.md), section 6).

- **The recipe says what may fill the gap.** A gratin of any vegetable isn't a gratin of anything. What fills it is checked before anything is made.
- **The recipe still has one owner.** When a fault in it is corrected, everything made from it is made again.
- **It is approved once, with the gap.** Each use is approved for what fills it, and for its cost.

**So it isn't a template.** Spec 09 used that word at first, but spec 07 already had it for something else. *Template* keeps the meaning in spec 07: how long to wait for something to start or come back, and what to do if it doesn't. A recipe of parts can name the template to use.

## 7. What it takes

**Every recipe ends in things that somebody has to provide.** Follow the lasagne down through its béchamel, and you come to milk, flour and an oven. Follow a program down, and you come to memory, processors and storage.

So a recipe's needs can be worked out from its ingredients. How they are put together depends on which kind it is:

| | Memory | Time |
|---|---|---|
| **A recipe of parts** | Added together, because all the parts are there at once | The slowest to start, if they start together |
| **A recipe of steps** | The most that is needed at any one moment | Added together, for steps that wait for each other |

An ingredient that is shared is already paid for. Only what it needs to do the extra work is new.

**A commitment is what a platform holds for one instance.** It is held whether or not it is being used, like a table that is booked. There are four amounts to know about, and the differences between them tell somebody something:

| | Means | What it is compared with |
|---|---|---|
| **Needed** | What the recipe says | With what is held: somebody asked for more than it needs, or the recipe is wrong |
| **Held** | What the platform has set aside | With what is used: it is being paid for and not used. With the room there is: whether one more will fit |
| **Allowed** | The most it may take. There may be no limit | With the room there is: what happens on a bad day, when everything takes all it may |
| **Used** | What it really takes | |

**Held and allowed aren't the same.** A restaurant may tell every cook that they can use up to ten eggs, and still have only a dozen. Docker works like that. It sets nothing aside for what it runs, and will allow a program more memory than the computer has. So for Docker, what is held is *nothing*, which is a fact. It isn't the same as not knowing. *(Added 24 December 2026, with [the plan for places](../history/places-plan.md).)*

**Something held that belongs to no instance we know** is worth finding too. It may be left over from something that was taken down.

A commitment and a topology look alike, but they face different ways. A topology is written afterwards, and says what one run used. A commitment is about now, and says what is set aside.

## 8. Places and platforms

### A place can be of any size

"Where is it running?" has several true answers. An instance may be in Paris, in one of the data centres there, in a cluster, and in the part of that cluster kept for the pricing team. Which answer matters depends on who is asking:

| Kind of place | What it is | Who asks |
|---|---|---|
| **Region** | A part of the world, such as Paris | Somebody whose data may not leave France |
| **Availability zone** | One group of data centres in a region, which can fail without the others | Somebody who wants two instances that won't fail together |
| **Cluster** | A group of computers run as one | Somebody about to switch it off |
| **Namespace** | A part of a cluster, kept for one team or purpose | Whoever pays for it |
| **Bucket, disk** | Somewhere that files are kept | Whoever is running out of room |

- **The list of kinds is open.** Each platform has its own words, and we use them. Adding a kind needs no change to the framework.
- **They don't form a single ladder.** A cluster often covers several zones, so a namespace isn't in any one of them. An instance is in both a namespace and a zone, and is recorded in both.

### A place is known by its location, and not by a name

A postal address says where a house is, step by step. The house needs no name, and nobody confuses 12 High Street in one town with 12 High Street in another. A place here works in the same way. Its **location** is every step down to it, and each step says what kind it is:

> region `paris` / cluster `main` / namespace `pricing`

It is written like any other address. The last step comes first, and the others follow as qualifiers:

> `pkg:place.kubernetes.namespace/pricing?cluster=main&region=paris`

- **The kind points to a definition in the catalogue,** which says what a namespace is, and what it is inside: a cluster, and that cluster's region. So the order of the qualifiers makes no difference.
- **Two places can't be confused.** Two clusters may each have a namespace called `pricing`, but their addresses differ. An address that leaves out the region is refused as the name of a place, because it could be more than one.
- **Leaving parts out is how to search.** `pkg:place/*?region=paris` is everything in Paris, of every kind.
- **A place has one address.** Its definition lists the qualifiers, and any other is refused. That Paris is in France is written once, in the entry for Paris.
- **A program that moves is still the same instance.** It is only in another place. Its location is recorded beside it, and is never part of its name.

### Specified in the catalogue, realised in the inventory

A place follows the same rule as everything else here. The catalogue says what is meant to be there, and the inventory says what is.

```yaml
# What each kind of place is. The catalogue has a few already, such as a region.
- entry: pkg:definition/place.kubernetes.cluster@1.0
  place: { description: Computers run as one., inside: { region: place.region }, close: false }
- entry: pkg:definition/place.kubernetes.namespace@1.0
  place:
    description: A part of a cluster, kept for one team or purpose.
    inside: { region: place.region, cluster: place.kubernetes.cluster }
    close: false

# The places themselves.
- entry: pkg:place.region/paris
  about: { description: Our region in France. }
- entry: pkg:place.kubernetes.cluster/main?region=paris
  about: { description: Our cluster in Paris., platform: kubernetes, owner: platform-team }
- entry: pkg:place.kubernetes.namespace/pricing?cluster=main&region=paris
  about: { description: For everything about prices., owner: pricing-team }
```

Both sides of this are built. [Spec 05](05-catalogue.md), section 50, has the catalogue's, and "One form for every platform", below, has the inventory's.

| | The catalogue says | The inventory says |
|---|---|---|
| **A place** | There should be a cluster in Paris, run by Kubernetes. This team owns it, and this is what it charges | This is the cluster that is there, and this much of its memory is held |
| **If only one of them has it** | It was specified, and isn't there: not made yet, or lost | It is there, and nobody specified it |

### Following one thing all the way down

Because both sides are linked, one program can be followed from what it is to where it is. Here is Java pricing 1.1, running twice in Paris:

| | Specified, in the catalogue | Realised, in the inventory |
|---|---|---|
| **The program** | Java pricing 1.1 | |
| **The image,** which is the program packed up, ready to run | A recipe of parts: the program, and the Java that runs it | One image, known by its fingerprint |
| **The deployment** | A recipe of parts: that image, twice, with 512 MB each, in the pricing namespace | What Kubernetes was asked for |
| **What runs** | | Two instances, made from that image. Both are in the pricing namespace, one in each of two zones, and each holds 512 MB |

So the question can be asked from either end. Start from the image, and see every cluster that runs it. That is the question to answer first when a fault is found in it. Or start from the cluster, and see every image, and who owns it.

**An image is an instance too.** Spec 01 says so: it exists, and it is known by its fingerprint. The link from a running program to the image it was made from is something that the platform knows, so it comes from there (below).

### We ask the platform, and don't replace it

Kubernetes already decides which machine a program runs on, and does it well. It doesn't know who asked for the program, which recipe it came from, or what depends on it. The inventory would ask the platform what it is holding, and join that to what we know.

| | What it does | What we would ask it |
|---|---|---|
| **Docker, Kubernetes, ECS** | Run programs | What is running, from which image, in which place, and how much memory and processor each one holds |
| **S3, a disk** | Keep files | How much is kept, and how much room there is |
| **Iceberg** | Organises files into tables, on storage such as S3 | Which files belong to which data. It isn't a platform here, because it has no room of its own |

Each platform needs a small reader of its own, and the rest of the system sees them all in one form.

### One form for every platform

Built, 24 December 2026, and tested with an invented platform that runs two kitchens. Docker is the first real platform with a reader ([`docker-reader`](../../framework/docker-reader/README.md)).

A reader looks, and writes a **report**. The inventory reads the reports, and never asks a platform itself. A report says:

- **Which platform, which place, and when.** A report covers one place, such as a computer. The platform's own identity for that place is there too, so that two computers given the same name are noticed.
- **Which kinds of place it would have found.** If it looks for benches, and a specified bench isn't in the report, that bench isn't there. If it doesn't look for benches, it says nothing about them.
- **What it found:** each thing, the places it is in, the image it was made from, whether it is running, and what it is allowed, holds and uses. What the platform can't tell is left out.

A report with anything else in it is refused, because a platform also knows things that shouldn't be passed on, such as passwords. Docker's reader has a guard of its own before that. It sees what Docker says only through two [lenses](08-lenses.md), which the readers' owner and whoever runs the computer have both agreed to.

The inventory joins the reports to the declared instances and to the places in the catalogue:

| It finds | It says |
|---|---|
| Something labelled as an instance that was declared | Where it is, including every place around it: under the window, in the main kitchen, in Paris |
| Something with no label, or whose instance nobody declared | That it is there, and is nobody we know |
| A place that isn't in the catalogue | That it is there, and wasn't specified |
| A specified place that a reader should have found, and didn't | That it should be there, and isn't |
| A label that says one instance, where the service itself says another | That they disagree. **What the service says counts,** because a label is only what somebody wrote on it |

- **A catalogue may allow what nobody declared,** with the same setting as for instances. Then the second and third aren't reported as problems, though they are still listed.
- **An old report says nothing about now.** After ten minutes, unless it is set otherwise, the inventory says where things *were*, and that it doesn't know where they are.
- **What has gone is still known,** with where it was and when it was first missed. Only what changed is recorded, and what is being *used* changes all the time, so that isn't kept.
- **It is reported, and doesn't affect whether the inventory is ready.** The Concierge uses it to choose the nearest instance (section 9).

**The catalogue already has entries called `location`,** and they mean something else: where a kind of data is found, such as the sales report's. They do have names. We call one a **data location**, in full, so that the two aren't mixed up. The capacity demo's disk, which has a size and a price, is really a place that was written down as a data location.

## 9. What this makes possible

**The nearest one.** *(Built: [spec 07](07-the-concierge.md), section 4.)* Every instance is in some places, and a caller is an instance too. The Concierge chooses the version first, and then the instance that shares the smallest place with the caller: the same zone if there is one, and otherwise the same region. Only some kinds of place count. Two programs in one namespace may be on different sides of a city, so each kind's definition says whether sharing it means being close. That is read by comparing two locations, and nobody has to measure a distance.

**Only in France.** *(Built, with it.)* A request can name a place of any kind as a **constraint**. Being near is only a **preference**.

**Not all in one place.** Two instances in one zone can fail together, and now that can be seen.

**What would stop?** Start from a place, and go up: these commitments, for these instances, which those recipes need, for these people. Today nobody can answer that before switching something off.

**What does it cost?** Start from what somebody asked for, and go down to what is held for it. That is what spec 09 needs before it can charge the caller.

**Will there be room?** The capacity demo can already see a disk filling up weeks ahead. With commitments, it could do the same for a cluster, and before a new instance is approved.

## 10. What exists, and what is missing

| Needed | Today |
|---|---|
| Versions and instances kept apart | Built (spec 01). A web address in a version's entry is still read, for a version with no declared instance |
| Several instances of one version | Built: each is declared with its own web address, and the inventory follows them all. No demo uses it yet |
| Recipes of steps | Built (spec 04) |
| Recipes of parts | **Partly.** The catalogue can hold them (section 6). One that puts a front before a module can be started, on the same computer. Others can't yet |
| A recipe that uses another | Built, for recipes of steps (section 5). No demo uses it yet |
| An ingredient left open | Built, for recipes of parts: what fills it is checked, and a filled recipe has a name of its own |
| Parts inside parts | **One level only.** A module in a program is allowed. A module in a program in a container isn't |
| What a recipe needs, in memory and so on | Built, for recipes of parts: a filled one adds up what its parts need. **Nothing compares it** with what is held or used yet. For recipes of steps, a step can have a cost, which the planner uses to compare plans |
| Places | **Partly.** They can be specified in the catalogue, and what is inside what is worked out (section 8). The inventory says which instance is in which place, for a platform that has a reader, and the Concierge can choose the nearest. Only Docker has a reader |
| Platforms and commitments | **Partly.** There is one form for what a platform says, with what each instance is allowed, holds and uses (section 8). Only Docker has a reader, and it holds nothing for anybody. The capacity demo knows the size and price of a disk, and the memory limit of one program |
| Which image a running program was made from | **Partly.** A platform's report says so, and everything made from one image can be found |
| Measuring what is used, and when it runs out | Built, in `measure` |

**If it is built, I suggest this order.** Each step is useful without the next:

1. **Put the web address with the instance,** so that one version can have several. The nearest one needs this, and so does everything after it. **Built** (section 3).
2. **Let a recipe use another,** for recipes of steps, with the four rules in section 5. **Built,** except for what section 5 says is missing.
3. **Add places, and read one platform.** Docker would do, on one computer and with no cloud account. It would show each instance, the image it was made from, where it is, and what it holds. The computer is one place, and each Docker network on it is another. A network isn't a namespace: it says who can talk to whom, and not who something belongs to. [The plan](../history/places-plan.md) had four steps, and the last was the nearest one. **Built** (sections 8 and 9).
4. **One recipe of parts, with an open ingredient:** the REST layer, filled with a kitchen's larder. [The plan](../history/parts-plan.md) had four steps. **Built** (section 6). `positions` would be the first real one.

The framework's parts can be built with a kitchen as their test. Nothing changes in the demos until the newcomer has finished reading them.

## 11. Decided, and still to settle

**From the user, 24 December 2026:**

- **The same version in London and in Paris is two instances,** and not two versions.
- **A recipe is how parts are brought together.**
- **What wraps a Java module as a REST service is a recipe,** and not a template. *(The user asked whether it would be best as one. This draft takes the answer to be yes.)*
- **Recipes can be brought together to make more complex ones,** as béchamel is used in other dishes.
- **Infrastructure and schedulers may come into scope,** so that what is committed to a recipe can be seen. *(The user was thinking out loud, so this isn't yet a decision to build.)*

**From the draft's open questions,** the same day, all as suggested:

- **"Recipe" is enough for both kinds.** Say "of steps" or "of parts" where it matters.
- **"Combination" and "copy" go.** They are a recipe of parts, and an instance.
- **A recipe of parts has an entry of its own,** `pkg:recipe/<name>@<version>`, because one with an open ingredient makes many different things.
- **Where something runs or is kept is a place.**
- **Only the platform says what is held.** What somebody meant to ask for is in the recipe, and the two are compared.
- **Near means in the same place.** Distances and measured times can come later. *(Settled further with the plan for places: only some kinds of place mean being close, and each kind says so.)*
- **The first platform is Docker.**

**Added by the user when settling it:**

- **Places are specified in the catalogue and realised in the inventory,** so that it can be seen, for example, that a Docker image is used in a Kubernetes deployment.
- **A place can be of any size and kind:** an availability zone, a cluster, a namespace and so on.
- **A place is known by its location, and not by a name.** Its location is every step down to it, from the largest.
- **A place is written like any other address,** and its kind points to a definition in the catalogue, which says what it is inside.
- **A place needn't be in the catalogue first.** One that is found and wasn't specified is reported, and each catalogue says whether that is allowed, as for instances.

**Noted for the future,** by the user: there may be more than one store of what is known, each with its own places, and an address will have to say more than `pkg:` can. [Spec 01](01-consistent-addressing.md#when-realms-touch), section 10, has the note.
