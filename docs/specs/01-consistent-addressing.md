# Spec 01: Consistent Addressing

**Status:** pass 1, settled 16 November 2026; section 9 has the author's first write-up, and a consistency pass brought it in line with the code and spec 02 (both 23 November 2026). Drafted from the notes below, refined item by item, and checked against The Governor v2 on 17 November 2026; the decisions are listed at the end.

**Pass 1** is the general spec: no language, no framework. Pass 2 is the JVM build, which is slice 1 of the walking skeleton in `amorphic-mlp` (`docs/history/walking-skeleton-plan.md`).

**Sources:** *Consistent Addressing - 2024* (unpublished note), *Coding the addressing - logically* (unpublished note), *Consistent Addressing Overview* (unpublished note).

---

## 1. Purpose

It may seem obvious, but it needs saying. Naming things unambiguously lets them be found, referenced and connected: in short, it makes them useful. Consistent addressing is how, just as a compiler resolves a method signature, Maven resolves a dependency, or a service is discovered.

## 2. Terms

| Term                                    | Meaning                                                                                                                                                                                               |
| --------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Address**                             | A name plus qualifiers that locates a thing, or similar things, across many dimensions. The dimensions are contributed over the life of the system, not fixed at design time.                         |
| **Logical address** ("it is a")         | Names the kind of thing: a capability, a version of it, an implementation of it. Many things can match.                                                                                               |
| **Manifestation address** ("it is the") | Names one specific thing that exists: this running service, this bean in this process.                                                                                                                |
| **Host**                                | The thing a manifestation runs in. It is addressed too.                                                                                                                                               |
| **Qualifier**                           | A further dimension that narrows an address, e.g. the language, CPU architecture or compiler flags.                                                                                                   |
| **Scheme value**                        | A value that carries the scheme saying how to read it, e.g. a version under a named version scheme. It lets different conventions live side by side without changing how addresses are passed around. |
| **Range**                               | A set of versions under one scheme, used where an exact version isn't required.                                                                                                                       |
| **Pinned address**                      | Always resolves to exactly the same thing, e.g. `pricing-calc@2.1?lang=java`. (The notes call this an immutable or fixed location.)                                                                   |
| **Floating address**                    | Records the range and constraints it was resolved against, so resolving it again later can pick up something newer, e.g. `pricing-calc@2.*`. (The notes call this a templated location.)              |
| **Narrowing / broadening**              | Moving down or up the ladder (section 3): adding or removing a dimension.                                                                                                                             |
| **Best match**                          | Choosing one address from many candidates by a stated strategy.                                                                                                                                       |
| **Canonical form**                      | The one text form of an address, so equal addresses always print the same.                                                                                                                            |

## 3. The ladder

Each rung narrows the one above it. Elsewhere in this spec, examples leave out the `pkg:amorphic/` prefix for brevity.

| Rung           | Example                                   |
| -------------- | ----------------------------------------- |
| Capability     | `pkg:amorphic/pricing-calc`               |
| Range          | `pkg:amorphic/pricing-calc@2.*`           |
| Version        | `pkg:amorphic/pricing-calc@2.1`           |
| Implementation | `pkg:amorphic/pricing-calc@2.1?lang=java` |

Every rung is logical ("it is a"). Below the ladder are the manifestations ("it is the"): the `java-pricing` service, or the bean inside the demo app (section 8).

**A built artefact is an instance, not a new rung.** A jar or image built from `pricing-calc@2.1?lang=java`, known by its hash, is an instance of that implementation, just as a car exists once it leaves the factory, before anyone drives it. A running service is an instance made from that artefact. So the ladder stops at implementation: everything below it is an instance, and instances are made from, or made of, other instances (section 9).

## 4. Grammar

An address has these parts:
- **realm:** the outermost namespace. Today it is always `pkg` (the PURL scheme), so it never varies. It leaves room for other realms later (section 10).
- **kind** (see 4.1)
- **name**
- **version or range**, as a scheme value (section 5)
- **qualifiers**, as key=value pairs

In plain speech the version is a qualifier too: both narrow the address. It is kept as a part of its own because it carries a scheme (section 5) and can be a range.

It is our own grammar, and PURL is one way to write it: `pkg:amorphic/pricing-calc@2.1?lang=java` reads and writes exactly. PURL argues for the concept but is aimed elsewhere: its versions are opaque, ranges live in the separate `vers:` spec, and it has no narrowing. So PURL is a bootstrap: if it starts to get in the way, another written form can replace it without changing the grammar (section 10).

**Canonical form:** the PURL form, with qualifiers sorted by key. So `?lang=java&arch=arm64` is always written `?arch=arm64&lang=java`, and two equal addresses always print the same.

### 4.1 Kind

A **kind** is a well-known alias that points to the address where the specification for that kind lives. The specification says what the kind means, and how to read the rest of an address of that kind. This is the scheme-value pattern (section 5) applied to the whole address: a version carries the scheme that says how to read it, and an address carries the kind that says how to read it.

A kind is a thing that has meaning to someone, so a type of thing (a package, a service, data), a catalogue's kind (capability, tooling, host) and others are all kinds. What makes something a kind is that it resolves to its specification. Because that specification is itself addressed, kinds can be catalogued, versioned and replaced like anything else, and new kinds can be added over the life of the system.

- **One primary kind per address.** It is the kind the thing is addressed under, and it decides how the address is read.
- **Other kinds are qualifiers or properties.** A thing that is also a capability to the governor, or a service to operations, says so there, so the same thing doesn't end up with several addresses.

- **The chain stops at a root kind.** A specification's address has a kind too, so one built-in root kind, "kind", has its meaning given rather than looked up.
- **A catalogue defines its aliases.** The same alias could mean different things to different people, so context chooses the catalogue, and the catalogue says what its aliases mean (the catalogue of catalogues).
- **In the demo,** capabilities and tooling are `pkg:amorphic/...`. For slice 1, `amorphic` stays the primary kind ("an amorphic addressable thing"), and capability, tooling and host become properties in the catalogue, so no address on disk changes. Slice 2 added two more kinds: `schema` for schemas and `envelope` for envelope specifications (spec 02). Slice 3 added `topology` for topologies (spec 03), and slice 4 `outcome` for what a caller asks for, kept apart from the capabilities that serve it (spec 04).

## 5. Versions as scheme values

A version is a scheme value. There is one named scheme for now, and ranges use the same scheme, so more schemes can be added later without changing the address.

- **Scheme:** dotted numbers, e.g. `2.1`, `1.0.3`. Compared part by part as numbers, with a missing part read as 0.
- **Same order, different version.** `2.1` and `2.1.0` sort as equal, but they are different versions, because they are written differently. A pinned address matches only the version exactly as written.
- **Default scheme.** A version with no scheme stated is read as dotted numbers, so `@2.1` stays `@2.1` and nothing on disk changes. The scheme is written only when it isn't the default.
- **Note for later: a symbol could declare the scheme.** The character before the version could say how to read it, e.g. `@` for dotted numbers and `#` for a git hash, with `$` and `%` free for others. But a symbol is another well-known alias, like a kind (4.1), so it too has to resolve to the address of its scheme's specification. How a non-default scheme is named and written is deferred until a second scheme is needed (section 10).
- **Range syntax: wildcards.** `2.*` means any version starting with 2, and `*` means any version. Comparisons (`>=2.1 <3`) can say more, and may come later as another range form.

The notes go further (semver with snapshots, Scala's short versions, git hashes). Those are later schemes, not pass 1.

**Note for later: a version names the behaviour spec, not the code.** Python 1.0 and Java 1.0 would both implement spec 1.0. A bug found leads to spec 1.1, which each implementation then has to prove it meets, for example with the commit that adds the tests plus a passing run. The operation contract (the API) stays stable while the instructions for how it works change. In the demo today, the version is still the code's version.

## 6. Narrowing and broadening

- A **narrows** B when A matches everything B states, plus at least one more dimension.
- **Broadening** drops a dimension: implementation → version → range → capability. A version broadens to the range around its first part: `2.1` → `2.*`.
- **A range is its own rung,** between capability and version: `pricing-calc` → `pricing-calc@2.*` → `pricing-calc@2.1` → `pricing-calc@2.1?lang=java`.
- **A manifestation doesn't narrow its logical address; it points to it** (it *realises* it, section 8). Narrowing stays within what a thing *is*: "Ford Focus 2021, petrol, 1.4L SLI" narrows "Ford Focus 2021", but no amount of narrowing names a particular car. So a search for a logical address only ever returns logical things. To find the instances, ask the inventory what realises it.

## 7. Best match

**Strategy (decided):** the highest version that satisfies the range, with qualifiers matching exactly.

**Resolution is per caller.** Different callers can resolve the same address differently at the same time. If a bug in a folded-in module is fixed fastest by a release in another language, one caller binds to the fixed version and the module folds back out to it, while other callers stay on the version they trust until they are ready to move.

- **No match is an error that names both sides:** what was asked for, and what the catalogue has. For example: "nothing matches `pricing-calc@3.*`; the catalogue has 1.0 and 2.1". Nothing falls back silently.
- **Withdrawn versions are the resolver's job.** A floating address (`pricing-calc@2.*`) skips withdrawn versions, so it never picks one. A pinned address (`pricing-calc@2.0`) still resolves, with a warning that it is withdrawn: it asked for exactly that version, and replaying a known bug depends on it. Because the rule lives in the resolver, every caller gets it.
- **Of two that fit equally well, one that may be used comes first.** `pricing-calc@1.0` names every build of that version. If one of them is withdrawn, another is chosen. *(Added 2 January 2027. Until then the order of their names decided, and a withdrawn build could win.)*
- **A deprecated version is a last choice, and comes with a warning.** It is one whose [spec](05-catalogue.md) has a known problem (section 53 there). A floating address finds it only when nothing else fits, and a pinned one always does. The warning says what is wrong, and which version to use instead. It doesn't count as deprecated where it is known to meet a spec that isn't (section 54 there). *(Added 2 January 2027.)*
- **Planned versions are never resolved,** pinned or floating: they aren't built yet. The no-match error still lists them, marked planned.
- **How to choose belongs to the caller's request, not to the address.** The address says *what* is wanted. The request also says what the caller prefers and will accept, and resolution weighs those. A caller might prefer the cheapest option and so accept a wider range of versions, or avoid a synchronous call, or want the quickest answer. Nearest and cheapest are preferences of this kind. Pass 1 supports one preference, the highest matching version, and the request is where more will go.

## 8. Manifestation addresses

**Decided:** a manifestation has its own address, separate from the logical address. It points to:

- **realises:** the logical (implementation) address it is an instance of, and
- **host:** the address of what it runs in.

This keeps "it is a" apart from "it is the". A host is itself a manifestation, so the demo app gets an address too.

**How an instance address is written** (decided 20 December 2026). An instance is named by an address of its own kind, so the same code reads both, and a search of the catalogue never finds a running thing by mistake: a catalogue refuses an entry of that kind.

| | Address |
|---|---|
| A service | `pkg:instance/java-pricing-v1.1` |
| A part inside a host | `pkg:instance/pricing-calc-1.1?host=demo-app-foldin` |

- An instance address has a name and nothing else, except `host` for a part. It has no version: what it realises has that, and a part's name carries its version so that two versions inside one host are two parts.
- **Parts go one level deep, for now.** A host has no host, so a part inside a part is refused, with a message that says so, until a real case needs one.
- **Names written before are still read.** A plain `java-pricing-v1.1` is `pkg:instance/java-pricing-v1.1`, and `demo-app-foldin/pricing-calc` is `pkg:instance/pricing-calc?host=demo-app-foldin`. Nothing already recorded is rewritten: it is read both ways.

**Note for later: a host may be a pool.** `host` could point to a logical thing, such as a DNS name fronting a load balancer, rather than one instance at an IP and port. Pass 1 points to one instance (section 10).

**An example.** "Ford Focus 2021, petrol, 1.4L SLI" says what a car is: it is logical, and lives in the catalogue. The car registered AB12 CDE is an instance of it: it lives in the inventory, and points back to that description.

**Identity and handle: the VIN and the plate.** A car can be re-registered with a new plate, but its VIN stays for life. In the same way, a manifestation has an identity that stays for life, and handles that can change: a service name, a URL, a container. A restarted or moved container is a new handle on the same identity.

- **What plays the VIN.** Identity is stamped on when an instance is made, and kept through new handles:
  - **A built artefact** (a jar or image): its hash. The same bytes always give the same identity.
  - **A running service:** assigned by whoever deploys it, at deployment (e.g. "java-pricing, deployment 7"). A restart keeps the identity and gets a new handle. Deploying a new artefact (2.0 replaced by 2.1) makes a new instance with a new identity.
  - **An in-process bean:** the host instance's identity plus the part's name, like an engine number inside the car.
- **A host has both addresses, like everything else.** Its logical address is in the catalogue ("amorphic-demo-app 0.1", like the car's model), and its instance address is in the inventory (this running app, like AB12 CDE). An in-process bean is a part of that host instance.
- **A binding is a handle, beside the address, not part of it.** `local`, or `remote` with a URL, says how to reach an instance now, like a plate. It can change while the address and the identity stay the same. This is how the demo's address table already works.
- **An instance can have several handles at once, each with its own scope.** A binding might be private to one namespace and exposed in another at the same time, and nothing is forced to be public. So who can reach an instance can change, as well as where it runs, while the address stays the same. (A car has one plate; this is where the analogy stops.)

## 9. System bill of materials

From *Consistent Addressing - 2024* (unpublished note): a system built from logical parts has as its output the manifestation of the system, made of the manifestations of its parts. That expands the SBOM (software bill of materials) into a *System* Bill of Materials.

**Instances are made of instances.** The car AB12 CDE has an engine, and that engine is itself an instance, with its own number, of "1.4L SLI engine". So an instance is made of instances of parts, each pointing to its own logical description. A System Bill of Materials is that tree, for a system.

**Combining modules makes a new module.** When two modules are consolidated, the result is a new logical thing with a life of its own: it has its own address, it is presumed remote like any other module, and its parts keep their addresses.

In the demo, what the system is made of isn't fixed at build time. It is what the app was built with (core folded in or not), plus the live table's routes and bindings, at a given generation.

**Some of it can be fixed at build time.** As an opt-in, a build can resolve local modules statically and strip their remote-shaped contracts for speed. Those parts of the bill of materials are then fixed when the system is built, at the price of the system losing the ability to repair itself there. The rest is resolved at run time.


Just as the thoughts appear.
For me this is a graph, a chain of relationships, only resolved when required. Just the same as a Maven pom, each links to the next and the next, unlike a maven each item is exactly a thing. Probably from manufacturing, if it needs two wheels, they may share a logical definition, but the instance is specific. My memory here is old so could fade, in a c++ build the linking to a library allows the application and library to use different builds, unlike Java where a common one is used.
In my mind the system would propose a shape, this would be resolved to ensure it can be realised in the context. Any gaps are determined and corrective action performed. At the moment, this could be to start up a web service to host a newer version of a module, or in the future to trigger a development agent to realise the module specification in the desired language, prove it, and allow the system to be built to match the constraints.

## 10. Out of scope for pass 1

- More version schemes (semver, git hashes, short versions), and how a non-default scheme is named and written (the notes have forms like `version/scheme/semver:1.0`; see also the symbol idea in section 5). Deferred until a second scheme is needed.
- Lenses and projections between addresses.
- Trust: signing, and proving an address resolves to a trustworthy thing.
- Qualities as qualifiers.
- Qualifiers that are themselves versioned, so one address carries several versions (e.g. an AI agent step with model, prompt and tool versions).
- Resolving floating addresses again over time.
- Comparison ranges (`>=2.1 <3`); pass 1 has wildcards only.
- Caller preferences beyond the highest matching version (nearest, cheapest, quickest).
- Realms other than `pkg`.
- A written form other than PURL, if PURL starts to get in the way.
- Sending a request to any implementation that meets the version asked for, whatever version it was built for. (Which ones it meets is recorded since 2 January 2027: [spec 05](05-catalogue.md), section 54.)
- A host that is a pool (a logical host, such as a DNS name fronting a load balancer), rather than one instance.

### When realms touch

*A note for the future, from the user, 24 December 2026, for when `pkg:` is replaced with an address form of our own. Nothing here is decided.*

A **realm** is the outermost part of an address (section 4). There may be more than one store of what is known, each with a realm of its own: two companies, say, or a team's catalogue and a cloud provider's. Where two of them touch, each side may share some of its concepts with the other. So the address will have to grow. What it would have to say:

- **Which realm a name or a location belongs to.** Both sides may have a cluster called `main` in Paris, and they aren't the same one. Today every address starts with `pkg`, so there is nowhere to say it.
- **That two names mean the same thing,** or nearly. One side may call a place a zone, and the other a data centre. A lens ([spec 08](08-lenses.md)) could let each see the other's in its own words.
- **Places inside places, to any depth.** A namespace is in a cluster, and the cluster is in a region ([spec 10](10-recipes-instances-and-resources.md), section 8). So a place is known by its location, which is every step down to it. For places this is settled: the address names the last step, its qualifiers name the others, and the definition of its kind says which is inside which ([spec 05](05-catalogue.md), section 50). Parts inside parts still have no such form (section 8).

Catalogues can already link to each other and pass a question on ([spec 05](05-catalogue.md), sections 28 to 34), but they all share one realm. Addresses already written would have to stay readable, as instance names did when their form changed. The early plan reached the same point about `pkg:`, for other reasons: items 7 and 8 [in its list for discussion](../history/walking-skeleton-plan.md#for-discussion).


## Decisions

16 November 2026, with Claude, for walking-skeleton slice 1:

- **Grammar:** our own, with PURL as one form; no purl library.
- **Versions:** scheme values; one named scheme for now (dotted numbers), for versions and ranges.
- **Manifestation:** its own address, pointing to what it realises and its host.
- **Best match:** the highest version that satisfies the range, with qualifiers matching exactly.
- **Canonical form:** the PURL form, with qualifiers sorted by key.
- **Default version scheme:** dotted numbers when no scheme is stated. A symbol declaring the scheme (`@`, `#`, `$`, `%`) is noted for later; it would be an alias needing its own address.
- **Range syntax:** wildcards (`2.*`, `*`); comparisons may come later. A range is its own rung on the ladder, between capability and version.
- **Manifestation and narrowing:** a manifestation points to (realises) its logical address; it doesn't narrow it. A search for a logical address returns only logical things.
- **Identity and handle:** a manifestation has a lifelong identity (the VIN) and handles that can change (the plate: service name, URL, container).
- **Instances are made of instances:** each part is an instance pointing to its own logical description; a System Bill of Materials is that tree.
- **Built artefacts:** a jar or image (known by its hash) is an instance, not a rung; a running service is an instance made from it. The ladder stops at implementation.
- **No match:** an error naming what was asked for and what exists; no silent fallback.
- **Withdrawn versions:** the resolver skips them for floating addresses; pinned addresses still resolve, with a warning.
- **Preferences:** how to choose (nearest, cheapest, quickest, highest version) is part of the caller's request, not the address. Pass 1 supports one: the highest matching version.
- **Host:** has a logical address (catalogue) and an instance address (inventory); an in-process bean is a part of the host instance.
- **Binding:** a handle (how to reach an instance now), kept beside the address, not in it.
- **Identity (the VIN):** an artefact's hash; a running service's identity is assigned at deployment and survives restarts, while a new artefact is a new instance; an in-process bean is the host instance plus the part's name.
- **Per-caller resolution:** different callers can resolve the same address differently at the same time.
- **Several scoped handles:** an instance can have several bindings at once, each with its own scope; nothing is forced to be public.
- **Combined modules:** consolidating modules makes a new logical thing with its own address; its parts keep theirs.
- **Kind:** a well-known alias pointing to the address of the kind's specification. One primary kind per address; any other kinds are qualifiers or properties. The chain stops at a built-in root kind, "kind". A catalogue defines its aliases, and context chooses the catalogue. In the demo, `amorphic` stays the primary kind, and capability, tooling and host become catalogue properties.
