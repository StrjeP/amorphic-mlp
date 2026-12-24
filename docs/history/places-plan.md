# Places: Plan

**Status: finished, 24 December 2026.** Drafted by Claude, and settled with the user the same day. All four steps are built. This is the third step of [spec 10](../specs/10-recipes-instances-and-resources.md), section 10.

## Intention

A restaurant has a kitchen in London and another in Paris. Somebody rings to ask which kitchens are making lasagne, and what would stop if the one in Paris closed for a day. Today our system can't say. It knows that two instances are running and how to reach each one, but not where they are.

Afterwards, it can answer four questions:

1. **Where is each thing running?** On which computer, and in which part of it.
2. **What was it made from?** The exact image, so that when a fault is found in one, everything made from it can be found.
3. **What may it use, and what is it using?** Memory and processors.
4. **What is there that nobody told us about?** And what should be there, and isn't.

Then a caller can be sent to the nearest one.

## What you would see

A sketch. The figures are real, from the test described below. The computer's name and the layout are only suggestions:

```text
computer office-mac: 4 processors, 4.87 GiB of memory
  network places-probe-net
    pkg:instance/probe-a    using 34 MiB, allowed 256 MiB
        made from image 7f0b6ae3ae24, amorphic/pricing-calc-py:1.0
    places-probe-b          using 34 MiB, no limit
        made from image 7f0b6ae3ae24, amorphic/pricing-calc-py:1.0
        nobody we know: it doesn't say which instance it is
```

## What Docker can tell us

Tested on 24 December 2026, with Docker 29.8 run by OrbStack on the user's Mac. Two containers were started from the pricing demo's Python image, and removed afterwards.

| Asked | Found | So |
|---|---|---|
| **Which image was it made from?** | The image's fingerprint, for each container | The link that spec 10 says is missing is there to be read |
| **Where is it?** | The computer's name, and every network the container is on. One was on two networks | An instance can be in several places at once, as the spec says |
| **What is held for it?** | A limit on its memory, or none. **Docker accepted a limit of 100 GB on a computer with less than 5** | The limit is a ceiling. Docker sets nothing aside, so it isn't a commitment |
| **What is it using?** | An answer, after about two seconds. Everything else took a small part of one second | This can't be asked every time the inventory looks |
| **Is it the same one after a restart?** | The container keeps its identity | A restart is the same instance, as spec 01 says |
| **What else does Docker give away?** | Every setting the container was started with, passwords included | Only named facts may leave the reader, and never the whole description |

The computer here isn't the Mac. It is a smaller one that OrbStack runs inside it, and its memory is the figure that counts.

## The steps

Each is a pull request of its own, and only the framework changes.

| | Step | Done when |
|---|---|---|
| 1 | **A location, and places in the catalogue.** Each kind of place has a specification, which lists the qualifiers that identify one, and says whether sharing it means being close. A place can have an entry, with a description, an owner and its platform | Two clusters each have a namespace called `pricing`, and they are never mixed up. Everything in Paris can be listed. **Done, 24 December 2026:** [spec 05](../specs/05-catalogue.md), section 50. Nothing uses it yet |
| 2 | **What a platform says, in one form.** The inventory joins what was found to what is known: the declared instances, and the places in the catalogue. It keeps a record, so something that has gone is still known | A test with an invented platform, two kitchens, finds an instance in each. It reports one that nobody declared, and a kitchen that should be there and isn't. **Done, 24 December 2026:** [spec 10](../specs/10-recipes-instances-and-resources.md), section 8. No demo gives it a report yet |
| 3 | **The Docker reader, and its lens.** It asks Docker, and writes what the lens shows. It can be run by itself, on any computer that has Docker. A lens can be agreed once for many items | It shows the listing above for real containers. Two containers that differ only in a password look exactly the same. The tests use answers recorded from Docker, so they don't need it. **Done, 24 December 2026:** [the reader's page](../../framework/docker-reader/README.md). No demo uses it yet |
| 4 | **The nearest one.** The Concierge chooses the version first, as now, and then the instance nearest to the caller. A caller can also insist, such as "only in France" | London is given the lasagne from London. If London closes, it is given the one from Paris, unless it said that only London will do. **Done, 24 December 2026:** [the Concierge's page](../../framework/concierge/README.md#the-nearest-one). No demo uses it yet |

**Step 4 can only be tested with invented places.** One computer running Docker is one place, and nothing on it is nearer than anything else.

## Settled

With the user, 24 December 2026.

**1. A place is written like everything else, and its kind points to a specification in the catalogue:**

> `pkg:place.kubernetes.namespace/pricing?cluster=main&region=paris`

- **The kind says how to read the rest.** `place.kubernetes.namespace` has a specification, which says what a namespace is and what it is inside. This is spec 01's own rule for a kind (section 4.1). The specification is in the catalogue. The namespaces that really exist are in the inventory, and each points back to it.
- **The qualifiers narrow it,** as `?lang=java` narrows a version. Leave out the region, and it asks for every `pricing` namespace.
- **The specification lists the qualifiers that identify a place,** and any other is refused. Otherwise one place could have two addresses, such as one that says `country=france` and one that doesn't. That France contains Paris is written once, in the entry for Paris.
- **`pkg:` stays for now.** It will become the realm in which the address is specified and instantiated.

The address code already read this form, and the order of the qualifiers makes no difference. One thing was new: searching by part of a kind, or by qualifiers alone, for "everything in Paris". Spec 10 said that an address can't hold a location because its qualifiers have no order. That was wrong, since the specification gives the order, and step 1 corrected it.

**2. There is a fourth amount, *allowed*:** the most that something may use. Spec 10 has the other three.

| | Means | Docker | Kubernetes |
|---|---|---|---|
| **Needed** | What the recipe says | Doesn't know | Doesn't know |
| **Held** | What is set aside, used or not | **Nothing** | Its *request* |
| **Allowed** | The most it may take | Its limit, or no limit | Its *limit* |
| **Used** | What it takes now | Known | Known, with an add-on |

- **For Docker, *held* says "nothing",** and isn't left blank. Docker makes no promise of room, and somebody choosing where to run a program should see that.
- **Is there room for one more?** Compare what is held with what the place has. **What happens on a bad day?** Compare what is allowed with what it has.
- **It isn't called a limit,** because the glossary uses that for the most a caller will accept, such as a cost.

Step 2 added the word to spec 10 and the glossary.

**3. A separate reader asks Docker, and Docker is seen through a [lens](../specs/08-lenses.md).** A program that can talk to Docker can also control everything on that computer. So the inventory still never asks it, as decided on 9 November.

> Docker → **the reader:** fetch and sort, then the lens → a file → the inventory

- **The reader is a command of its own,** run by somebody who can already use Docker. It only asks, and never starts, stops or changes anything.
- **The lens is the only way out of it.** It is a page of rules that a person can read. It says what is shown, and what is left out and why.
- **Each platform has a lens of its own,** and they all show the same form. That is the "one common form" of spec 10.
- **The services still say who they are.** Docker says where something is, and what it was made from. If the two disagree, that is reported, and what the service says is what counts.
- **The file says when it was written.** Past a certain age, the inventory says that it doesn't know where things are now.

Tried on 24 December 2026, with today's lens and a real container's description, which held 139 facts and an invented password. The lens showed the image, the network, the memory allowed and the instance. Changing the settings changed nothing that was seen. A lens that said it left the settings out, and showed them, was refused.

It also showed what was missing. Step 3 built both:

- **Docker's answer has to be sorted first,** by a small piece of code. The lens can't list the names of the networks, or read a label whose name has dots in it. It says "not recorded" for the label, which is wrong.
- **A lens is agreed for one item at a time,** and containers come and go. It has to be agreed once for every container on a computer, by its owner and by whoever runs that computer.

**4. A label on the container says which instance it is,** and nothing else does:

> `dev.amorphic.instance = pkg:instance/java-pricing-v1.1`

- **The container's settings are never used,** though the pricing demo gives its services the same address in one of them. Docker gives all the settings as one list, passwords included, so the lens leaves out the whole list.
- **A container with no label is shown as nobody we know.** That includes the pricing demo's, until each service is given a label, which is one line each. That waits for the newcomer to finish.
- **A label is only a claim.** The service itself still says who it is.

**5. A Docker network is called a network.** *Namespace* is for Kubernetes, and for any other platform that has them:

> `pkg:place.docker.network/amorphic_default?computer=office-mac`

- **They answer different questions.** A namespace says who something belongs to, and a program is in exactly one. A network says who can talk to whom, and a container can be on several.
- **Whoever runs the reader names the computer,** and the reader refuses to run without a name. Docker called the test computer `orbstack`, after the tool that runs it, so two computers could easily share a name. Docker's own identity for the computer is recorded beside it, to show if two were given the same one.

Step 1 corrected spec 10, which said that a network can stand for a namespace.

**6. Each kind of place says whether sharing it means being close,** in its specification. The smallest shared place that does is the nearest.

| Means being close | Doesn't |
|---|---|
| Computer, zone, region | Namespace, network, cluster |

- **Spec 10 said only "the smallest place they share",** and that goes wrong. Two programs in one namespace may be on different sides of a city. Step 1 corrected it.
- **When we don't know where something is,** it depends on what was asked. "The nearest, please" is a preference, so it can still be offered, after those that are known to be near. "Only in France" is a rule, so it is refused, and the caller is told why.
- **If two are equally near,** the Concierge chooses as it does today.

## Things to watch

- **The word "place" was used already,** by the inventory and the Concierge, for a web address where a version is reached. Step 1 gave that one other words, in the code's notes and private names. Nothing that a demo prints used it.
- **Two kinds of fingerprint.** On this computer, the image's fingerprint is the same as the one it would be fetched by. Some set-ups of Docker give two different ones. The reader should keep both where they differ.
- **A replaced container is a new one.** Docker gives it a new identity, though our instance may be the same. So the container is only how the instance is held now, as a web address is how it is reached.
- **It shows everything on the computer,** including containers that have nothing to do with us. That is the point of the fourth question, but the page should say so.

## Not in this plan

- **Kubernetes, ECS and S3.** Each would be another reader, in the same form.
- **Recipes of parts,** which would say how much is *needed*. That is the next step of spec 10.
- **Cost.** It needs a price for each place, and somebody to charge.
- **Any change to a demo.** When the newcomer has finished, the pricing demo could show where its services are, since it already runs in Docker.
