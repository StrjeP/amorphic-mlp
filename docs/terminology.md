# Terminology

**Status: decided, 11 December 2026.** Written as a draft before slice 0 of the agent demo, because drift was suspected, and gone through item by item the same day; each section says what was decided. This is the glossary the specs (`docs/specs/`) share. The last renames in the code were made on 22 December 2026: `Aspects.Sort` is `Aspects.Kind`, and `version` on the catalogue's wire is `changeNumber`. `champion` had already gone.

Sources read: specs 01 to 05, `CLAUDE.md`, the three demo plans and the two articles.

The words are in order of how much trouble they cause, worst first.

## 1. Model

| Meaning today | Where |
|---|---|
| The definition of a sort of catalogue entry: which aspects it may have, their schemas, which are fixed (`pkg:model/outcome@1.4`) | Spec 05 pass 4, `:catalogue` (`Model`, `Sort.MODEL`) |
| A language model (Opus, Haiku) | The agent demo plan |

**The clash.** The agent demo will hold both in one catalogue: the model of a version entry, and the model a prompt runs on. "The version's model" would mean either.

**Decided, 11 December 2026.** A language model is a logical thing, like the Ford Focus: its entry is in the catalogue (`pkg:model/claude-haiku-5-5`), and it may be quietly refined over its life while its name stays. Each refinement in use is an instance in the inventory. For our own models a refinement can be a version we know; for an external model we record that it exists, as served from a given date, and may later probe or benchmark it to notice a refinement and record a new instance. A prompt on a model is then made of two instances, the prompt and the model's refinement (spec 01 §9). The catalogue's definitions of sorts of entry take **definition** (`pkg:definition/…`, `Definition`, `Sort.DEFINITION`), renamed in the code, the root, both demo catalogues and the docs.

**Rule: the inventory never forgets an instance.** A retired instance stays on record, as retired, so old topologies keep their meaning; each role in a topology also names what was asked for and what it resolved to, both logical (spec 03).

The suggestion as it stood: keep **model** for the language model, the everyday word that readers will bring with them, and rename the catalogue's to **shape** or **definition** (`pkg:definition/outcome@1.4`). The catalogue's use is internal, and the rename touches the root and `Aspects.Sort` only.

## 2. Stage

| Meaning today | Where |
|---|---|
| A step of the pricing story, each with its address table (stages 0, 1, 1b … 4; `stage-4a.yaml`) | Pricing demo, `demos/pricing/run/addresses/` |
| How widely something may be seen: `private`, `shadow`, `canary`, `everyone` | `Visibility`, the catalogue's `visibility` aspect |
| A staging location, where a team keeps copies (`pkg:location/staging-*`) | Pipeline demo |

**The clash.** "Stage shadow" (visibility) and "stage 4a" (story) appear in the same paragraphs of `CLAUDE.md`.

**Decided, 11 December 2026.** **Stage** is the visibility word only. The pricing story's stages become **steps** throughout the pricing demo: the command becomes `./demo step <id>` (`stage` kept as an alias), its output says "Step 3b", and the README, guide, story, article, tour and `CLAUDE.md` follow; the `stage-*.yaml` files and the dated history in older plans keep their names, with a note. Done in its own pull request after this one, with the tour rerun so the guide's captures are real.

The suggestion as it stood: **stage** stays the visibility word (it is in the catalogue and the code). The pricing story's stages become **steps of the story** in prose; the files can keep their names. **Staging** is fine: it is a plain English word for a different thing, and a location's name.

## 3. Plan

| Meaning today | Where |
|---|---|
| A recipe applied to one input in one context, every step resolved and routed: "a plan is what runs" | Spec 04 §5 (`Router`, "one `Routing` snapshot per plan") |
| What the planner devises: the intended shape, addressed `pkg:plan/<name>?hash=`, turned into a recipe by `PlanRecipe` | `:planner`, `docs/history/planner-plan.md` |
| "A plan is the intended shape, a topology the shape that ran" | `CLAUDE.md` |

**The clash.** Spec 04's plan is resolved and about to run; the planner's plan comes before any recipe exists. The two meet in the composer, which runs the planner's plan "as a plan of its own".

**Decided, 11 December 2026.** **Plan** is the planner's only: plan → recipe → route → topology. Spec 04's plan, the recipe applied to one request with each step's route chosen once, is now a **run** (the code's `Run` already was): spec 04, the composer's and the pricing app's comments and `CLAUDE.md` say so. A **route** is one step's choice (`Route`).

The suggestion as it stood: **plan** is the planner's: the intended shape, before a recipe. Spec 04's resolved recipe is a **route** (it is already called that in `Route` and "the route is chosen once per plan"), and what it ran on is its **topology**. So: plan → recipe → route → topology, each a distinct thing.

## 4. Gate

| Meaning today | Where |
|---|---|
| The governor's evidence threshold before a move ("the eval gate", "a gate of matching results") | Agent and pipeline plans, governor rules |
| A step put into a recipe to stop harm ("a safety gate", "gates found and built to order") | Agent plan, decisions 7 and 12 |

**The clash.** The agent demo has both in one panel: the eval gate holds `refund-rule@1.0`, which is itself a safety gate.

**Decided, 11 December 2026.** **Gate** is the governor's threshold only. A step that passes data through or stops the run is a **check** (the planner's `kind: check`): `refund-rule` and the blocking rule. `anonymise` changes the data (`update`). In prose all three are **safeguards**. The agent plan, the README, the pipeline article and the series picture say so.

The suggestion as it stood: **gate** is the governor's threshold. A step that stops or passes data is a **check**, which is already the planner's word (`kind: check`). "The system adds a check", "a check built to order".

## 5. Instance, implementation and manifestation

**Decided, 11 December 2026: follow spec 01,** as suggested below. The agent plan's decision 8 now says so.

| Meaning today | Where |
|---|---|
| **Spec** (2 January 2027)**:** what a version has to do, with an entry of its own in the catalogue, whoever builds it (`pricing-calc@1.1`). It is never run | Spec 05 §52 |
| **Deprecated** (2 January 2027)**:** the state of a spec with a known problem. What was built for it carries on, and nothing new is brought in for it. It names the version to use instead. *Withdrawn* is stronger: it may not be used | Spec 05 §53 |
| **Meets** (2 January 2027)**:** a build meets a spec if it gets every one of the spec's test cases right. It may meet several, whatever it was built for | Spec 05 §54 |
| **Instruction** (2 January 2027)**:** what a person asked for, recorded in their own words, such as "The pricing should be in Java". The governor works towards it and each proposal quotes it, but it counts as no evidence and approves nothing | Spec 05 §55 |
| **Implementation:** the lowest logical rung, a version plus qualifiers (`pricing-calc@1.1?lang=java`), in the catalogue | Spec 01 §3 |
| **Instance / manifestation:** a specific thing that exists, with an identity for life: a running service, a bean, or a built artefact known by its hash. In the inventory; it `realises` an implementation | Spec 01 §8, spec 03 §5, `Instance` |
| **Instance:** "the actual prompt on a model", in the inventory | Agent plan, decision 8 |

**The clash.** Spec 01 puts the qualifiers that say how something is made (`lang`, CPU, compiler flags) in the catalogue, as the implementation; decision 8 puts the model in the inventory and says nothing in the catalogue names it. Both can be right, but they are not the same yet.

**Suggestion.** Follow spec 01, which already fits:
- the **version** (`draft@1.2`) is the specification: contract and evals;
- the **implementation** (`draft@1.2?model=claude-haiku-5-5`) names what it is made with, in the catalogue, as `lang=java` does: this is where permission can sit, since it is about the model;
- the **instance** is the prompt itself, known by its hash, as a built jar is: in the inventory, realising that implementation, and named in the topology of every call it answers.

A new model is then a new implementation and a new instance; a new prompt text for the same version and model is a new instance only. Code realising the same version is `draft@1.2?lang=java`. "Manifestation" and "instance" mean the same; keep **instance** in prose and code, and mention manifestation once, in spec 01.

## 6. Version

| Meaning today | Where |
|---|---|
| A behaviour under a capability (`pricing-calc@1.1`) | Spec 01 |
| The catalogue's version: the number of its last change ("38") | Spec 05 pass 3 |
| The eval set's version ("eval set version 3") | Agent plan |
| An app's version ("amorphic-demo-app 0.1") | Spec 01 §8 |

**The clash.** Mild. "The catalogue at version 38" beside "version 1.1" reads oddly but rarely confuses.

**Decided, 11 December 2026.** **Version** is for addressed things only (capabilities, outcomes, apps, the eval set as `pkg:evals/<name>@3`). The catalogue's number is its **change number** ("the catalogue at change 38"), in the specs and docs now. The wire field (`version` on answers, copies and events) became `changeNumber` on 22 December 2026, in the catalogue service, the app and the inventory together.

The suggestion as it stood: keep **version** for addressed things. The catalogue's number is its **change number** ("the catalogue at change 38"), which is what it is. The eval set is an addressed thing (`pkg:evals/<name>@3`), so it keeps version.

## 7. Role and use

| Meaning today | Where |
|---|---|
| **Role:** champion, shadow, canary | Spec 03, `PricingRoutes`, the topology |
| **Use:** serve, canary, shadow | `Visibility`, `Resolver`, lookups |

**The clash.** Two words for one idea, and **champion** and **serve** for the same role.

**Decided, 11 December 2026.** **Use** (serve, canary, shadow) and **serving** in words; champion goes. Spec 03 notes it now. The pricing demo's prose and output change in the same pull request as stage to step, after this one; code identifiers (`champion` in `PricingRoutes`, the topology's fields, governor rules) followed soon after.

The suggestion as it stood: **use** everywhere: serve, canary, shadow. "Champion" is in the code 481 times, so the rename is mechanical and can wait for a quiet slice; prose can switch now.

## 8. Requirement, want, expectation, contract, clause, condition, demand

| Word | Meaning today | Where |
|---|---|---|
| **Contract** | What a version is sent, requires and ensures | `:planner` (`Contract`) |
| **Clause** | `<schema> is <condition>, …`, one per field | `:planner` (`Clause`) |
| **Condition** | A named fact about a dataset (`deduplicated`, `anonymised`) | `:planner`, `Quality` |
| **Want** | What a problem asks for, as clauses | `:planner` (`Problem`) |
| **Expectation** | What an outcome is judged against: quality, deadlines, happy and unhappy actions, match runs | `:expectation` |
| **Milestone** | What we should be told on the way to something, by a time worked back from the day it is for, or a fair time after we asked if that is later. Being told never meets an expectation | `:expectation` |
| **In danger** | Said of an open expectation when, by the last word we were given, it can't be met. It is still waiting: nothing has happened yet | `:expectation` |
| **Revised** | An open expectation given new terms. What it was, why, and who agreed stay on record | `:expectation` |
| **Open expectation** | One case of an expectation, on record from when it is opened until it is met or given up | `:expectation` |
| **Promise** | Not used: it is an **expectation**, which is **met** or **not met** | Dropped, below |
| **Requirement** | "A new requirement on the outcome", a want added to it | Agent plan, prose only |
| **Demand** | A specification with no instance, raised when nothing ensures a want | Agent plan, decision 12 |

**The clash.** "Requirement" is new and overlaps "want" and "requires". "Requires" already means what a contract needs from its input.

**Decided, 11 December 2026.** **Requirement** is dropped: the governor proposes a **want** on the outcome. **Requires** keeps its contract meaning. The agent plan says so.

**Decided by the user, 21 December 2026.** **Promise** is not a word of ours. It had come in with the second act of the pipeline demo, for an open expectation. A promise is made by whoever does the work, while an expectation is held by whoever is waiting for it: a shop never promised us its file, we expect one. What somebody outside tells us is their **word**, recorded beside the expectation, and it never meets one.

The suggestion as it stood: drop **requirement**: the governor proposes a **want** on the outcome. Keep the rest, which are distinct: a contract is made of clauses, a clause names conditions, a want is a clause an outcome asks for, an expectation is how an outcome's runs are judged, and a demand asks for something that doesn't exist.

## 9. Capability, action and step

| Meaning today | Where |
|---|---|
| **Capability:** the top rung, what something does (`pricing-calc`) | Spec 01 |
| **Action:** a catalogued version with a contract, as the planner sees it | `:planner` (`Action`) |
| **Step:** one part of a recipe: a capability address and where its input comes from | Spec 04 |

**The clash.** Small. "Action" is the planner's view of a version, which is fair, but the prose sometimes says action where it means capability.

**Decided, 11 December 2026: keep all three;** action stays inside the planner, and prose elsewhere says capability or step. As suggested: keep all three, as they are: a capability is what can be done, a step is its place in a recipe, and action stays inside the planner.

## 10. Aspect

| Meaning today | Where |
|---|---|
| A part of an envelope with a schema and a body | Spec 02 |
| A part of a catalogue entry with a schema and a body | Spec 05 pass 3 |
| "The prompt bound to the topology as an aspect" | Agent plan, decision 8 |

**The clash.** None in meaning: both are a named part with a schema and a body. But topologies have no aspects today, so decision 8 adds a third place.

**Decided, 11 December 2026.** **Aspect** keeps its one meaning, and topologies gain no aspects: each role names the instance that answered, and the instance's own record holds the prompt (§5). As suggested: keep **aspect** to mean exactly that, wherever it is. Then decide whether a topology's roles gain aspects, or the topology names the instance and the instance's own entry holds the prompt. With §5, the second is enough: the topology already names the instance.

## 11. Smaller ones

**Decided, 11 December 2026, as suggested:** **kind** in words (and in the code since 22 December 2026, `Aspects.Kind`); **withdraw** for the catalogue state and **retire** for taking an instance out of service, the pipeline demo's `retire-<v>` keeping its name since it does both; **pipeline** in prose only; **problem** as it is.

- **Sort and kind.** `pkg:<kind>/…` is spec 01's kind; the catalogue's sort is derived from it (`Aspects.Sort`). Two words for one thing. Suggest **kind**.
- **Withdraw and retire.** Withdrawn is a lifecycle state; retired is what the pipeline demo calls the decision that sets it, and what the pricing demo calls removing a service. Suggest: **withdraw** for the catalogue state, **retire** for taking an instance out of service.
- **Pipeline.** Used in prose for a recipe and its runs together. Fine in prose; never in code.
- **Problem.** The planner's input. Fine.

## 12. Finding a version to use

**Decided, 23 December 2026,** with [spec 07](specs/07-the-concierge.md). All of it is built, and the pricing demo uses it.

| Word | Meaning |
|---|---|
| **Concierge** | Tells a caller which running version meets its needs, and where it is. It doesn't make the call |
| **Request** | What a caller needs, with its constraints, who is asking, and how they will ask if they say |
| **Constraint** | Something the answer must meet: a version, a range of versions, or a quality such as the language |
| **Preference** | How to choose when several versions meet the constraints |
| **Directions** | The Concierge's answer: which version, where it is, every way to call it, and why |
| **On trial** | Said of a version the address table has only as a shadow or a canary, and that has never been the serving one |
| **Binding** | The link between one version and the address where it is reached. It is **expected**, **confirmed**, **lost**, **failed** or **ended** |
| **Template** | An expectation written once for a technology, and used each time something of that technology is deployed or lost |

**Legacy** is not used. Which version is the old one changes with every release, so a caller names a version or a range.

## 13. Seeing a thing for a purpose

**Decided, 24 December 2026,** with [spec 08](specs/08-lenses.md). The first step is built, and Docker is looked at through one ([`docker-reader`](../framework/docker-reader/README.md)). No demo uses it yet.

| Word | Meaning |
|---|---|
| **Lens** | Shows one addressed item to a viewer, for one purpose, with only what that purpose needs. It takes what is recorded, in various aspects, and produces a result made of specific aspects |
| **Item** | Anything with an address, when it is being looked at |
| **Viewer** | Whoever is looking: a person or a program |
| **Purpose** | What the viewer is doing at that moment. An envelope has a `purpose` as well, which says what kind of envelope it is: write "the envelope's purpose" in full until that field is renamed |

## 14. An answer made of parts

**Decided, 24 December 2026,** with [spec 09](specs/09-answers-made-of-parts.md). Built since: recording every way that a version can be called, a front for REST, and a recipe that uses it, which can be proposed, approved, started, and replaced when it is out of date. No demo uses it yet.

| Word | Meaning |
|---|---|
| **Part** | One of the things a recipe of parts brings together (section 15) |
| **Front** | A part that changes how something is asked for, such as a REST layer over a module. If it also changes what is seen, it is a lens. The one for REST works for any module |
| **Limit** | The most a caller will allow, such as an amount of memory or a time to start. There isn't one yet for a price or a response time |
| **Accept** | How far the caller will let the system go to find an answer: **single**, **running**, **known** or **new** |
| **Requestor** | Whoever asked for something new. They would own what is made, and pay for it, so they are one of the two who have to agree |

**Combination** and **copy** were used for a few hours, and aren't any more. They are a recipe of parts, and an instance.

## 15. What a thing is, how it is made, and what it takes

**Decided, 24 December 2026,** with [spec 10](specs/10-recipes-instances-and-resources.md). Recipes of steps are built, and one can use another. Places can be written in the catalogue, and the inventory can join them to what a platform says. The Concierge can choose the nearest instance. Docker has a reader, and other platforms don't yet. Recipes of parts can be written in the catalogue, and one that puts something in front of a module can be started. **Version** and **instance** mean what they did (section 5).

| Word | Meaning |
|---|---|
| **Recipe** | How something is made: what it needs, and how that is brought together. A recipe never runs. What runs is an instance made from it, or a run of it |
| **Recipe of steps** | Gives a result, and is over when the result is there. The composer and the planner work with these |
| **Recipe of parts** | Makes something that stays until it is taken down, such as a service |
| **Ingredient** | One thing a recipe needs. It may be the result of another recipe, or be **left open** for whoever uses the recipe to choose. In a recipe of parts, each one is a **part** |
| **Module** | A piece of a program that does one job, and that can be picked up and used in other programs. It says what it answers, where to start, which settings it must be given, and how much room it needs. Only a module can fill a part left open |
| **Filled recipe** | A recipe of parts with nothing left open. It has a name of its own, and says which recipe it fills and with what |
| **Place** | Somewhere that things run or are kept, of any size: a region, an availability zone, a cluster, a namespace, a disk. It is known by its location, and not by a name. Specified in the catalogue, and realised in the inventory |
| **Location** (of a place) | Every step down to it, each with its kind: region `paris`, cluster `main`, namespace `pricing`. It is written as an address, `pkg:place.kubernetes.namespace/pricing?cluster=main&region=paris` |
| **Kind of place** | What a place is, such as a region or a namespace. Its definition in the catalogue says what one is inside, and whether sharing one means being close |
| **Near** | In the same place, of a kind that means being close. The smaller the place that two things share, the nearer they are. It is a preference: use **only** for a rule, such as "only in France" |
| **Platform** | What runs a place, and shares out the room in it, such as Kubernetes |
| **Commitment** | What a platform is holding for one instance, whether it is used or not |
| **Needed, held, allowed, used** | Four amounts, of memory and so on. What the recipe says something needs; what the platform sets aside for it; the most it may take; and what it takes now |
| **Report** (a platform's) | What one platform says is there, at one moment. Every platform's has the same form |
| **Reader** (a platform's) | A small program that asks one platform, and writes its report. The inventory never asks a platform itself |

- **Say "allowed", and not "limit".** A limit is the most that a *caller* accepts, such as a price.
- **A web address isn't a place.** It says how to reach something, and not where it is. The code used "place" for both until 24 December 2026.
- **A template isn't a recipe.** It says how long to wait for something to start or come back, and what to do if it doesn't (section 12).
- **A `location` entry in the catalogue is older, and means something else:** where a kind of data is found. Write "data location" in full for that one.

## What would change

If all the suggestions above are taken:

- **Specs:** 01 (add model as a qualifier example), 03 (role becomes use), 04 (a resolved recipe is a route, plan is the planner's), 05 (the catalogue's model becomes definition; change number).
- **Code:** `Model` and `Sort.MODEL` renamed, `champion` renamed to serve; neither urgent, both mechanical.
- **Docs:** `CLAUDE.md`, the agent plan (gate and check, requirement and want, decision 8 against §5), the articles where they use stage for the story.
