# Spec 08: Lenses

**Status:** settled, 24 December 2026. Drafted by Claude from a discussion with the user and the notes below, then settled with the user; the decisions are listed at the end. **The first step is built,** the same day: one item with several aspects ([the `lens` part](../../framework/lens/README.md)). The first use of it is to look at what Docker says ([`docker-reader`](../../framework/docker-reader/README.md)). Section 10 says what is missing.

**Sources:** the Metadata, Envelope, Consistent Addressing and Governance articles, and the catalogue notes. Builds on [spec 01](01-consistent-addressing.md) (addresses, and who may have a version), [spec 02](02-envelope-and-uniform-access.md) (aspects) and [spec 05](05-catalogue.md) (the catalogue). The example is a person called Ana, who is invented.

---

## 1. Purpose

Ana is one person. She is also somebody's aunt, somebody's patient, and the owner of a car that is being repaired. Each of those people needs to know something about her, and none of them needs to know everything. The garage needs the car's registration. The doctor doesn't.

The things in a system are like that too. A service is something to call, something with libraries inside it, and something that costs money to run. Today each of those views is separate code, and nothing says that they are views of the same thing.

A **lens** is how one addressed thing is seen by somebody, for one purpose. It shows what that purpose needs, and no more.

## 2. Terms

These are in [the glossary](../terminology.md) too.

| Term | Meaning |
|---|---|
| **Item** | Anything with an address: a person, a module, a dataset, a host |
| **Aspect** | A named group of details about an item, with a form of its own (spec 05) |
| **Lens** | Takes what is recorded about an item, in its various aspects, and produces a result made of specific aspects |
| **Viewer** | Whoever is looking: a person or a program |
| **Purpose** | What the viewer is doing at that moment |

## 3. What a lens does

This is a lens for a doctor who is treating Ana on a ward:

| Recorded about Ana | Used? | Seen through the lens |
|---|---|---|
| Birth: date and place | The date only | Her age, on the day it is asked |
| Blood: group and Rhesus factor | All of it | The same |
| Allergies: penicillin | All of it | The same |
| Vehicles, finances | No | Nothing |

- **The item stays the same.** Ana has one address, through every lens. A lens never makes a second Ana.
- **It chooses.** Most of what is recorded is left out, on purpose.
- **It can combine.** One result may draw on several aspects, and one aspect may feed several lenses.
- **It can work things out.** An age comes from a date of birth. Often the answer is enough without the fact: "over 18: yes" gives no birthday away.
- **It only reads.** It never changes what is recorded.

**A lens is often one-way.** Nobody could rebuild Ana from what the garage sees. The idea comes from functional programming, where a lens can usually be used to write back as well. Here it is expected to lose things, and has to be honest about it.

## 4. What a lens states

A lens has an address and a version, and will be an entry in the catalogue. For now it is a file of its own, in this form:

```yaml
- entry: pkg:lens/ward-patient@1.0
  about: { description: What a doctor needs to treat somebody on a ward }
  owner: { name: ward records }
  for: { relationship: treating-doctor, purpose: treat }
  reads: [birth, blood, allergies]
  shows:
    patient:
      schema: pkg:schema/ward-patient@1.0
      details:
        age: { years-since: birth.date }
        blood-group: { copy: blood.group }
        rhesus-factor: { copy: blood.rhesus }
      needs: [age, blood-group, rhesus-factor]
    allergies:
      schema: pkg:schema/allergies@1.0
      details:
        allergic-to: { copy: allergies.list }
      needs: [allergic-to]
  leaves-out:
    birth.date: only the age matters here
    birth.place: it makes no difference to treating her
```

- **`for`** says who may look through it, and why (section 6).
- **`reads`** is the most it may touch. It can't read an aspect that it doesn't name.
- **`shows`** is what it produces. Each aspect has a form of its own, so whatever reads aspects today can read these.
- **`leaves-out`** says what is lost from the aspects that it does read, and why. A lens is refused if this doesn't agree with what it shows.

**A lens is rules that a person can read,** and holds no program. Working out an age is a rule from a short, fixed list. There are two so far: `copy` and `years-since`. Anything more waits until something needs it.

**It isn't part of an address.** The address says what the item is, and stays the same through every lens. A request names the item, and the purpose beside it.

What is left out is stated here, and is the same for everybody. An answer about Ana doesn't list it, because "finances: left out" would already say that there are some.

## 5. When it can't show enough

Losing something on purpose is part of a lens. Losing something that the purpose needs is a fault. To give Ana blood, her group alone isn't enough: the Rhesus factor matters too.

So a lens says what its purpose **needs**. If it can't show that, it says so:

- **"Not recorded" is never shown as "none".** If nothing is written down about Ana's allergies, the lens says so. It doesn't show an empty list.
- **It never guesses,** and never fills a gap without saying so.
- **The answer says when each part was recorded,** and when it was asked.

## 6. A lens is a guard

**No lens means no view.** Somebody without a lens for what they are doing sees nothing. It is Ana's own record that takes part or doesn't, as the Governance article has it.

To begin with, this holds only where an item asks for it. Everything in the catalogue is open unless it says otherwise, and closing it all at once would stop what works today. So an item may say that it can only be seen through a lens, and new kinds of item start that way.

**A lens is chosen by two things together:**

| | Example |
|---|---|
| **The relationship** | A nurse on her ward. Her nephew. Her financial adviser |
| **The purpose** | Checking that she is awake. Giving her medicine |

A relationship is recorded as an aspect of the item, so that it has an owner and a history like the rest.

The same nurse uses one lens to check that Ana is awake, and another to give her medicine. The first doesn't show her medical history.

**You use the lens for what you are doing now.** Tom is Ana's nephew, and her financial adviser. At a family party he uses the family lens. He is still her adviser, but he isn't there as one.

**Each look is recorded:** who looked, at what, through which lens and for what purpose.

If a look can't be recorded, nothing is shown. A refusal says only that there is no lens, whether or not the item exists, because the difference would tell somebody something. The record has the real reason.

This has a limit. A purpose is what the viewer says it is, and it may not be true. A lens can't prove it, but the record means that it can be questioned later.

## 7. A combined view is a lens of its own

When Tom advises Ana on money, it may help to see something about the family too. That isn't the family lens laid over the financial one. It is the financial lens with one more aspect, and that is a lens of its own, with its own purpose, owner and evidence.

**Lenses can't be stacked freely,** because two harmless views can show something together that neither shows alone. A postcode and a date of birth can often pick out one person. If anybody could add lenses together, they could build a view of everything out of small, approved pieces.

## 8. How a lens earns its use

Lenses are made by experts, who may be people or AI. Whoever makes one, it is owned, and it goes the same way as any other change here: written, tested, approved by name, tried beside what is used now, and withdrawn with a reason if it is wrong.

Holding the details isn't a reason to have a lens over them. A company can't make one that shows everything it holds just because it can. Two things stop it.

**The evidence has to show two things:**

| | How it is tested |
|---|---|
| **It shows enough** | Examples: for this item, the purpose needs to see this |
| **It shows no more** | Pairs: two people who differ only in something left out must look exactly the same through the lens |

The second is the one that is easily forgotten. If changing where Ana was born changes what the ward sees, the lens is letting something through.

**Whoever gains can't be the only one who approves.** Somebody who speaks for the item has to agree as well: for a person, themselves or somebody trusted to act for them; for an entry in the catalogue, such as a dataset, its owner.

So an agreement is for one lens over one item, and two different people give it. Either can take it back. If the lens is edited, both are asked again.

**One agreement may cover many items,** if one person speaks for all of them. Everything that runs on a computer comes and goes, and nobody would agree to each one. So they are a **group**, with an address of its own, and the lens is agreed for the group, whatever comes to be in it. That is safe only because a lens names each detail that it shows. Something new that is recorded later isn't shown until a lens says so. Looking at all of them at once is recorded as one look, at the group. *(Added 24 December 2026.)*

## 9. Two kinds that come up often

**Between versions.** An entry written under one version of a definition is read under another. The purpose is to read it in the newer form. It may have to leave something out, and it may need something that was never recorded, so section 5 applies. This is what the catalogue has been waiting for ([spec 05](05-catalogue.md), section 23).

**Across items.** Ana's treatment history isn't all recorded with Ana. Each treatment has a doctor and a hospital. One lens could join them:

- There is still one item at the centre. It is Ana's history, reached from Ana's address.
- Each item joined has its own say. Being allowed to see Ana doesn't open the doctor's own record.
- If one of them refuses, the lens says that something is missing. A history that is shorter than it should be, and doesn't say so, is dangerous.

Joining is for later. The form in section 4 should leave room for it.

## 10. What exists, and what is missing

The `lens` part does what sections 3 to 8 describe, for one item held by the program that uses it. One part of the system uses it, to look at what Docker says of a computer. The table is about the rest, which doesn't yet. Also missing: lenses kept in the catalogue, a trial beside what is used now, and anything across items.

| Needed | Today |
|---|---|
| Items with one address, and details in aspects | Built: the catalogue |
| Seeing only some aspects | **Partly.** A caller can ask for fewer aspects, but it is the caller who chooses, and nothing stops it asking for all of them |
| Who may see something | **Partly.** An entry can name the callers who may have it. They see all of it, or none. The system's own parts see everything |
| Why they are looking | **Only a little.** A lookup in the catalogue says whether a version is wanted to serve or to be compared, and nothing more |
| No lens, no view | **The opposite.** An entry that says nothing is open to everyone, so that older content still works |
| Knowing that viewers are who they say | **Missing.** The demos record the name they are given |
| Written, tested, approved by name, tried and withdrawn | Built, for the rules in [the forced change demo](../../demos/forced-change/README.md) and the prompts in the agent demo. A lens could go the same way |
| Agreement from whoever the details belong to | Built, for teams in the pipeline demo |

There are also some lenses that nobody has called lenses. The shared code reads an instance's name in an old form and a new one, and four demos each have code to read decisions written in an older form. None of it says what it loses.

## 11. Decided

24 December 2026, by the user:

- **A lens is a view for a task,** with the least detail that the task needs. Changing version is one use of it.
- **It is knowingly lossy in places,** so it doesn't always work both ways.
- **It takes what is recorded, in various aspects, and produces a result made of specific aspects.** It can use basic facts to fill an aspect.
- **Who is looking decides which lenses they may use.** One person may have several.
- **It is a guard,** and covers the purpose as well as the person.
- **A combined view is a lens of its own.** The rest of the time, a viewer uses the lens for what they are doing.
- **Lenses are made by experts, human or AI, and are owned and governed,** with evidence and promotion. Nobody may invent one just because they hold the details.
- **Joining several items** through one lens comes as the idea grows.

From the draft's open questions, the same day, all as suggested:

- **Somebody who speaks for the item has to agree to a lens,** besides whoever gains from it. For an entry in the catalogue, that is its owner.
- **What is open today stays open.** An item may say that it can only be seen through a lens, and new kinds of item start that way.
- **A lens is rules that a person can read,** with a short, fixed list of things it can work out.
- **A relationship is an aspect of the item.**
- **"Purpose" is the lens's word.** An envelope has a `purpose` too, which says what kind of envelope it is (spec 02). That field gets another name when the envelope next changes. Until then, write "the envelope's purpose" in full.
- **A lens isn't part of an address.**
- **If anything is built, it starts with one item and several aspects,** no joining, and Ana as the test. The first real use would be the pricing app's own entry in the catalogue. That has waited since 20 December, because an entry must be one kind of thing, and the app is a host.

**Left for later:** joining items, writing back through a lens, proving that a purpose is true, and lenses between file formats, or between batch and streaming, which the notes also describe.
