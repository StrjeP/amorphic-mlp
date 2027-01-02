# Spec 05: Catalogue

**Status:** pass 1, settled 1 December 2026: drafted by Claude from the notes below and the slice 5 decisions, then settled with the user. Pass 2 (lookups, sections 9 to 14), drafted by Claude on 4 December 2026 from section 7, the notes below and the visibility work, at the user's request. Pass 3 (entries made of aspects, and the catalogue as a log of changes, sections 15 to 21), drafted by Claude on 5 December 2026 at the user's request. Pass 4 (the definition in the catalogue, sections 22 to 27), drafted by Claude on 5 December 2026 at the user's request. Pass 5 (more than one catalogue, sections 28 to 34), drafted by Claude on 5 December 2026 at the user's request. The decisions are listed at the end.

**Pass 1** is the general spec: no language, no framework. Passes 2 to 5 are the JVM build, which is slice 5 of the walking skeleton in `amorphic-mlp` (`docs/history/walking-skeleton-plan.md`).

**Sources:** *A catalogue for all seasons* (unpublished note), *Directory a simplified Catalogue* (unpublished note), *Catalogue from trying to make it* (unpublished note). Builds on [spec 01](01-consistent-addressing.md) (addresses, resolution), [spec 02](02-envelope-and-uniform-access.md) (bindings), [spec 03](03-topology.md) (instances) and [spec 04](04-composition.md) (outcomes and recipes).

---

## 1. Purpose

Everything else asks the catalogue what exists. Routing asks which versions of a capability there are, where each may run and how it is reached. The composer asks for an outcome's recipe. The inventory compares what is running against it. The governor only proposes versions it lists and hasn't withdrawn.

So the catalogue is a part like any other. It has its own address, and it is reached through a binding, so it can run in-process or as its own service, and move between the two, without any reader changing. And because so much reads it, readers keep a copy and are told when it changes, rather than asking again on every call.

The notes go much further: catalogues that work together instead of being merged, identity and versions on both the inside and the outside, lenses between specifications, and policy. Pass 1 is the thin start. One catalogue, read whole, kept as a copy, with changes announced.

## 2. Terms

| Term | Meaning |
|---|---|
| **Catalogue** | The record of what exists and may run: capabilities and their versions, tooling, outcomes and their recipes, schemas, and the rule on undeclared instances. Addressed like anything else. |
| **Store** | Where the catalogue's content is kept. In pass 1 that is a file edited by hand. The store isn't the catalogue: the catalogue is the part that serves it. |
| **Append only** | Nothing is removed from the catalogue. Entries are added; a version that should no longer be used is **withdrawn**, with the reason, which is a logical delete. So the catalogue at any moment is a view of everything added up to then. |
| **Change number** | The number of the catalogue's last change (section 17), so it names the catalogue as of one point in time. It says which copy a reader has, and whether it is current. In pass 1 it was a hash of the content, called the catalogue's version; the name changed in the docs on 11 December 2026 and in the code and on the wire on 22 December 2026. |
| **Copy** | What a reader keeps: the content plus its version. |
| **Change event** | A short notice from the catalogue: "I am now at change N". It carries no content. |
| **Subscription** | A reader's request to be sent change events. It is a lease that the reader renews. |

## 3. What it holds

In pass 1 the catalogue holds:

Because the catalogue is append only, "current" means the catalogue **as of now**, and its history is the same catalogue as of an earlier time. Withdrawn and planned versions stay in it; readers decide what to do with them (a floating request skips a withdrawn version, a pinned one resolves it with a warning, spec 01).

- **Capabilities and tooling.** Each version has an address, where it may run (`local`, `remote`), how it is reached (`access`: the envelope or an adapter), and whether it is withdrawn or planned.
- **Outcomes** and their recipes (spec 04).
- **Schemas**, each with an address and its content.
- **`accept-undeclared`**: whether an instance may answer without being declared first (spec 03).

Declared instances stay separate (`instances.yaml` in the demo). They say what has been allocated, not what may exist. They also say where: a version may have several instances, each with its own web address ([spec 10](10-recipes-instances-and-resources.md), section 3). An older entry gives one address for the version itself (`service`), which is used only if no instance of it is declared with an address.

## 4. Address and binding

The catalogue is tooling, under its own address, for example `pkg:amorphic/catalogue@0.1?lang=java`. Like the other tooling it has an entry in the routing table, with a serve entry and nothing else:

- **`local`**: it runs in-process in the reader's host, reading its store directly.
- **`remote`**: it runs as its own service, and readers reach it over HTTP.
- **No entry** means local.

Only a human moves it. Readers don't change when it moves: they get the same content at the same change either way.

## 5. Reading

In pass 1, a reader reads the **whole catalogue in one go**, with its version:

```json
{ "address": "pkg:amorphic/catalogue@0.1?lang=java", "changeNumber": "38", "catalogue": { … } }
```

The schemas' content is included, so a reader needs nothing else. Remotely this is `GET /catalogue`.

A reader may pass on the copy it has. The version says which copy that is, so two readers can tell whether they agree.

## 6. Keeping a copy, and change events

1. **On start**, a reader reads the catalogue and keeps the copy.
2. **It subscribes** to change events. Remotely that is `POST /subscriptions` with the URL the events should go to; in-process it is a listener.
3. **When the store changes**, the catalogue first checks that the change only adds: every address it served before must still be there (withdrawn is fine). If one is missing, the edit is **refused**: the catalogue keeps serving the version it had, sends no event, and reports the refused edit with the missing addresses until the store is put right. Pass 1 keeps no history, so it compares with what it has served since it started. Otherwise it works out the new version and sends a change event to every subscriber.
4. **On an event** whose version differs from its copy, the reader reads the catalogue again.
5. **The subscription is a lease.** The reader renews it every few seconds, and each renewal answers with the current change number. So an event that was lost, or a catalogue that restarted and forgot its subscribers, is put right at the next renewal. If it differs, the reader reads again.
6. **If the catalogue can't be reached**, the reader carries on with its copy and says so: its copy is now **stale**, with the time it was last confirmed. The inventory reports this.

So a reader asks again only on start, on a change, and to put right something it missed. A reader never works on a half-read catalogue: a read either replaces the whole copy or leaves it as it was.

In-process and remote behave the same, so moving the catalogue changes how quickly an edit reaches readers, but nothing else.

## 7. Lookups (the next pass)

Reading the whole catalogue is the thin start. The catalogue the notes describe answers **lookups by address**: "what do you have for this?", answered at the rung asked for (spec 01). These are the reads pass 1 makes from the whole copy, and each would become a lookup:

| Who | Needs | As a lookup |
|---|---|---|
| Routing, when a table is applied | Each role's version: where it may run, its service, how it is reached, whether withdrawn | `pkg:amorphic/pricing-calc@2.1?lang=java` → that version's entry |
| Routing, for an adapter or the envelope | The schemas a version uses | `pkg:schema/pricing-calc-convert-request@1.0` → the schema |
| The composer, per run | The outcome's recipe | `pkg:outcome/quote` → the best-matching recipe |
| The handshake | The rule on undeclared instances | a policy lookup on the catalogue itself |
| The governor | A capability's versions that aren't withdrawn | `pkg:amorphic/pricing-calc@*` → a list |
| The inventory | Everything, to compare with what runs | a listing by kind, the one read that stays broad |

With lookups, change events would name the **addresses that changed**, so a reader drops only those entries from its copy and reads them again when next asked. Answers could also say how long they may be kept, as the directory notes suggest.

## 8. Out of scope for pass 1

- Lookups by address (section 7), and events that name what changed. Pass 2 (sections 9 to 14).
- More than one catalogue, catalogues working together, and redirecting a lookup to another catalogue.
- Lenses between catalogue specifications or versions.
- Writing through the catalogue. The store is edited by hand.
- Reading the catalogue as of an earlier time. The history is there in principle (nothing is removed), but pass 1 serves only the catalogue as of now, and keeps no earlier versions to serve.
- Policy (security, lifecycle, approval) on catalogue entries.
- Keeping subscriptions across a restart (the lease puts that right).
- Reading the catalogue through the envelope (`invoke`). It is reached by plain HTTP, like the other tooling.

## 9. Pass 2: ask, don't copy

Pass 1 gave every reader the whole catalogue to keep. The notes ask for the opposite: the aim is not to take everything out of the catalogue and keep a disconnected copy, but to ask it what you need and be guided by the answer. Pass 2 does that. A reader asks a **lookup**, and keeps only the answers it was given, in a **cache**.

Three things follow:

- **The catalogue decides what a caller may see.** Visibility (spec 01: a stage and the callers allowed) is applied by the catalogue when it answers, not left to each reader to filter a full copy.
- **A reader only hears about what it asked.** A change event names the addresses that changed, and a reader refreshes only the answers those touch.
- **The catalogue chooses.** For a lookup that wants one thing (an outcome's recipe, say), the catalogue resolves it and says which, with the same rules as anywhere else (spec 01).

## 10. Lookups

A lookup is an address at any rung plus the **context** it is asked in:

| Part | Meaning |
|---|---|
| `address` | What is asked for: `pkg:outcome/quote`, `pkg:amorphic/greeter@1.*`, `pkg:schema/text@1.0`. |
| `caller` | Who is asking (a name; how callers are named is open, spec 01), or nobody in particular. |
| `use` | What it is wanted for: to **serve**, to serve as **canary**, or to be compared as a **shadow**. |
| or `tooling` | The system's own reading (routing, the inventory, the governor), which sees every entry whatever its visibility. |

The answer:

```json
{ "address": "pkg:amorphic/catalogue@0.1?lang=java", "changeNumber": "38",
  "asked": { "address": "pkg:outcome/quote", "caller": "shop", "use": "serve" },
  "entries": { "capabilities": {}, "outcomes": [ … ], "schemas": [] },
  "chosen": "pkg:outcome/quote@1.0", "warnings": [] }
```

- **`entries`** is a piece of the catalogue in the catalogue's own shape: every entry whose address the request matches and that the caller may have for that use. Withdrawn and planned entries are included (readers decide what to do with them, section 3); entries the caller may not see are not. Capabilities come with their kind and description, schemas with their content.
- **`chosen`** is the entry the catalogue resolves the request to for that caller and use, with any **`warnings`** (a pinned request for a withdrawn version). When nothing can be chosen, **`noMatch`** says why, naming what was asked and what there is. A tooling lookup has no `chosen`: it reads entries.
- **`changeNumber`** is the number of the catalogue's last change when it answered (section 2). Every answer carries it, so a reader can say which catalogue its answers came from.

Remotely a lookup is `GET /lookup?address=…&caller=…&use=…` (or `&tooling=true`).

## 11. The two broad reads

Two reads stay broad, and both are for the system's own tooling:

- **The listing:** every capability and piece of tooling with all its versions, at their kind (no outcomes, no schemas). The inventory compares it with what runs, the governor proposes from it, and the planner plans over the contracts in it. `GET /listing`.
- **The policy:** the rules the catalogue holds about itself, today `accept-undeclared` (spec 03), which the handshake asks. `GET /policy`.

Each carries the catalogue's change number, like a lookup.

## 12. The reader's cache

A reader keeps a **cache** of the answers it has been given, keyed by what it asked (address and context), plus the listing and the policy once read. It replaces the pass 1 copy.

1. **On a lookup**, the cache answers from what it holds if that answer is current; otherwise it asks the catalogue and keeps the answer.
2. **On a change event**, it marks as not current every answer whose request matches an address the event names. A new version added to the catalogue matches the ranges that would now include it, so those are re-asked too. The listing and the policy are marked on any change. Answers marked are asked again the next time they are wanted, not straight away.
3. **The lease** works as in pass 1, and a renewal still says the catalogue's change number. If it differs from the last one the reader heard of, the reader doesn't know what changed, so it marks every answer.
4. **If the catalogue can't be reached**, an answer it holds is served as it was and the cache is **stale**, with the time it was last confirmed, as in pass 1. A lookup it has never been given fails, saying the catalogue can't be reached.
5. **When the catalogue moves** (the routing table's entry, section 4), the new place is asked for its policy and listing first, so a place that doesn't answer refuses the table. Then the cache forgets every answer from the old place and asks the new place again each lookup it held, so what was working keeps working if the new place later can't be reached.

Pass 1 promised that a reader never works on a half-read catalogue. With a cache of answers that becomes: **each answer is whole and stamped with the change number it came from**. Answers from different changes can sit side by side, which is safe because an answer is only kept while nothing it asked about has changed.

## 13. Change events name what changed

A change event becomes `{ "address": …, "changeNumber": …, "changed": [ … ] }`. `changed` lists every address whose entry was added or altered: a new version, an outcome, a schema, a changed visibility or access. A change to a capability's kind or description names each of its versions. A change to the policy names the catalogue's own address. An event without `changed` means "something changed": the reader marks everything.

## 14. Who asks what, in pass 2

| Who | Asks |
|---|---|
| The composer, per run | `pkg:outcome/<name>` for the caller who asked the outcome, to serve; uses `chosen` |
| Routing, when a table is applied | each routed version, exactly, as tooling: where it may run and how it is reached |
| Routing, for the envelope or an adapter | each schema a version uses, to serve |
| The handshake | the policy |
| The inventory, the governor and the planner | the listing |

Still open after pass 2:

- **Routing and stage.** Routing reads its versions as tooling, so a version's stage doesn't yet decide whether the table may route it as the serving version, canary or shadow (spec 01's visibility, still open there too).
- **Aspects.** An entry is answered whole. Asking for one part (access, contract, visibility) is the next step, and the planner's "what ensures this?" would be a search over the contract part.
- **How long an answer may be kept** without asking, as the directory notes suggest. The cache keeps an answer until an event or a renewal says otherwise.
- **The listing is a copy in all but name.** It is kept for tooling, which has to see everything; whether tooling should ask narrower questions is open.
- **More than one catalogue**, and redirecting a lookup to another one.

## 15. Pass 3: entries made of aspects, a log of changes

After pass 2 a reader asks for what it needs, but underneath the catalogue is still one document: one file, one version for the whole of it, entries answered whole, and the shape of an entry fixed in code. The notes ask for the opposite: "bundles of information in separate aspects", a catalogue that is versioned throughout, and a definition that can grow "without rebuilding the engine". Pass 3 lays that foundation:

- **An entry is an identity and its aspects.** Each part of what the catalogue says about a thing (where it may run, how it is reached, its contract, who may have it) is an aspect with its own schema, the way an envelope is a header and named aspects (spec 02).
- **The catalogue is a log of changes.** Every change is appended, numbered, and never edited. The catalogue's change number is the number of the last change. What the catalogue holds now is the log read from the start; what it held earlier is the log read up to an earlier number.
- **A reader can ask for some aspects** of an entry instead of all of it.

What stays as it was: addresses, lookups, the listing and the policy, the cache, change events naming addresses, append only, and published contracts never changing.

## 16. Entries and aspects

An **entry** is an address and a set of named **aspects**. An aspect has a **schema** (an address, spec 02) and a **body**, the content that schema describes:

```json
{ "address": "pkg:amorphic/pricing-calc@2.1?lang=java",
  "aspects": {
    "placement": { "schema": "pkg:schema/catalogue-placement@1.0",
                   "body": { "locations": ["remote", "local"], "service": { "name": "java-pricing", "url": "…" } } },
    "access":    { "schema": "pkg:schema/catalogue-access@1.0", "body": { "via": "envelope" } } } }
```

What kind of entry an address is follows from the address:

| Kind | Address | Aspects it may have |
|---|---|---|
| capability | a name, no version: `pkg:amorphic/pricing-calc` | `about` (kind: capability or tooling, description) |
| version | a version, and qualifiers: `pkg:amorphic/pricing-calc@2.1?lang=java` | `placement` (locations, and in older entries a service), `access`, `contract`, `visibility`, `lifecycle` (withdrawn, planned) |
| spec (added 2 January 2027, section 52) | a version with no qualifiers, and the aspect `spec`: `pkg:amorphic/pricing-calc@2.1` | `spec` (description), `contract`, `lifecycle` (deprecated, withdrawn; section 53) |
| outcome | `pkg:outcome/<name>@<version>` | `about` (description), `recipe` (input, steps), `visibility` |
| schema | `pkg:schema/<name>@<version>` | `content` (the schema's file, and its text when served) |
| location (added 10 December 2026) | a name: `pkg:location/<name>` | `about` (description, owner, environments), `lifecycle`, and `storage` (added 13 December 2026: size, delay for each file, price, and `step`, how much more can be had at a time) |
| outcome, also (added 13 December 2026) | | `reads`: the kinds of data its runs read, and for how long after the day an item is for, so that a use can be found before anything is deleted |
| dataset (added 13 December 2026) | a name: `pkg:dataset/<name>`, a kind of data; its items carry an `id` and aren't entries | `about` (description, owner), `retention` (how long it is kept, how long it must be quick to read, what it can be rebuilt from; not fixed, since an owner may change their mind) |
| template (added 23 December 2026, spec 07) | a name: `pkg:template/<name>`, a technology | `about` (description, and `runs`: remote or local, if it is the one for whatever runs that way), `starting` and `coming-back` (how long each may take, and what to do then). Two are built in. A version may name another with a `template` aspect, once the catalogue adds that to its own version definition |

The aspects and their schemas are the catalogue's **definition**. In pass 3 the definition is built in: each aspect name has one schema, `pkg:schema/catalogue-<aspect>@1.0`, and an aspect not in the definition is refused. Storing the definition in the catalogue itself, so it can change version like everything else (the notes' DDL comparison), is the next step (section 21).

A version belongs to its capability: a version's entry can only be added once its capability's entry is there.

## 17. The log

The store is a list of **changes**, in order. A change does one of two things:

- **Sets aspects of an entry.** It names the entry's address and gives each aspect it sets, whole; aspects it doesn't name are kept. The first change to an address adds the entry. A change may carry a `note` saying why.
- **Sets the policy** (section 11): `accept-undeclared`.

Changes are numbered from 1 in the order they appear. **The catalogue's change number is the number of the last change.** (Called its version until 11 December 2026, `docs/terminology.md` §6; the wire field is still `version`, renamed later with the service, the app and the inventory together.) The same log always gives the same catalogue, and a plan or an answer that records version 23 can be read back against the log up to change 23.

The log is **append only**:

- An earlier change is never edited or removed. An edit to the store that alters one is refused, and the catalogue keeps serving what it had.
- Some aspects are fixed once given, because they are part of what their version is: a version's **contract** (published contracts never change, as before) and a schema's **content**. A later change that sets one differently is refused, and so is an edit to a schema's file in place: publish a new version instead.
- Every other aspect can be set again by a later change. That is how a version is withdrawn (`lifecycle`), moved (`placement`) or given to more callers (`visibility`), and the log keeps what it was before.

A store that has always been hand-edited reads naturally as a log: each entry is added by a change, and the history (a version added, later withdrawn with the reason) is in the file in the order it happened.

## 18. Asking for some aspects

A lookup (section 10) may name the **aspects** it wants: `GET /lookup?address=…&tooling=true&aspects=access`. The answer then holds only those aspects of each entry it matches; asking for none means every aspect. Routing, for one, only needs a version's `access` to reach it.

An answer's `entries` become a list of entries in the form above. A version's capability entry comes with it, so the reader has the kind and description. The listing is the same form: every capability entry and every version entry.

Which entries match, which the caller may see and which one is chosen are worked out on the whole entry, whatever aspects are asked for. Asking for fewer aspects changes what comes back, not what is chosen.

## 19. What changed

A change event still names addresses (section 13), now read straight from the log: the addresses of the changes after the last one the reader heard of. A change to a capability's entry names the capability and each of its versions; a change to the policy names the catalogue's own address. Naming aspects in events, so that a reader who asked only for `access` isn't told about a change to `visibility`, is left for later.

## 20. Who asks what, in pass 3

As in pass 2 (section 14), except that routing asks for a version's `access` only, as tooling.

## 21. Still open after pass 3

- **The definition in the catalogue.** The aspect schemas become catalogue entries, so a new aspect needs no new code and the definition can change version, with lenses between versions later.
- **Aspects in change events** (section 19).
- **More than one catalogue**: a private workshop catalogue beside a published one, with a lookup redirected from one to the other for callers allowed to see it. This is the next step towards the larger demo: a new capability, and recipes the planner makes, start in the workshop and are published once evidence and a human say so.
- **Routing and stage**, **how long an answer may be kept** and **the listing as a copy**, as in section 14.

## 22. Pass 4: the definition in the catalogue

*Renamed 11 December 2026:* this pass first called these entries **models** (`pkg:model/<kind>@<version>`). They are now **definitions** (`pkg:definition/…`, `Definition`, `Kind.DEFINITION`), because a language model is a catalogue entry of its own and keeps the word (`docs/terminology.md` §1).

After pass 3 the catalogue's entries are made of aspects, but which aspects there are, and what each one may hold, is still code. The notes ask for the definition to be "stored in the catalogue", as a database holds its own definition language, so the catalogue can grow "without rebuilding the engine". Pass 4 does that:

- **Each kind of entry has a definition entry** saying which aspects that kind may have, and the schema of each.
- **Each aspect's schema is a schema entry**, a JSON Schema, and every aspect body is checked against it.
- **Adding an aspect is a change to the catalogue, not to code:** a schema entry for it, and a new version of the definition that names it.

## 23. Definitions

A **definition** is an entry addressed `pkg:definition/<kind>@<version>`: `pkg:definition/version@1.0`, `pkg:definition/outcome@1.1`. It has one aspect, `aspects`, naming each aspect the kind may have, its schema, and whether it is fixed once given:

```yaml
- entry: pkg:definition/version@1.1
  aspects:
    placement:  { schema: pkg:schema/catalogue-placement@1.0 }
    access:     { schema: pkg:schema/catalogue-access@1.0 }
    contract:   { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
    visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
    lifecycle:  { schema: pkg:schema/catalogue-lifecycle@1.0 }
    owner:      { schema: pkg:schema/catalogue-owner@1.0 }
```

The same aspect name may have a different schema in different kinds: a capability's `about` has a kind and a description, an outcome's only a description.

**Which definition applies.** For each kind, a change is checked against the highest version of that kind's definition in the catalogue at that point in the log. A definition is fixed once given, like a contract: to change one, publish a new version.

**Versions of a definition.** Within a major, a later definition must keep every aspect of the earlier ones, with the same schema and the same fixedness; it may add aspects. So everything written under an earlier definition stays valid under a later one. A new major (a definition that drops or changes an aspect) needs **lenses**, which let an entry written under one version be read under another ([spec 08](08-lenses.md)). Lenses are not built yet, so a new major of a definition is refused for now.

## 24. The root

The catalogue can't read its first change without a definition, so a **root** is built in, shipped with the catalogue:

- the five definitions at `1.0`: `capability`, `version`, `outcome`, `schema`, and `definition` itself (one aspect, `aspects`, fixed);
- the schemas they name, `pkg:schema/catalogue-<aspect>@1.0` (and `catalogue-capability-about`, `catalogue-outcome-about` for the two `about`s).

The root's entries are part of the catalogue like any other: they come back from lookups (`pkg:definition/version`, as tooling) and resolve like any schema, but they have no change number, because they come before the log. They are the pass 3 definition, written down.

What stays built in: how an address says which kind it is (`pkg:definition/…` is a definition, `pkg:outcome/…` an outcome, `pkg:schema/…` a schema, a name with a version a version, a name alone a capability). A new kind needs code for now.

## 25. Checking aspects

When a change is read, each aspect it sets is checked:

1. the aspect must be named by the kind's definition in force at that change;
2. its body must satisfy the aspect's schema (JSON Schema, the draft each schema names);
3. an aspect the definition marks fixed can't be set again differently.

A failure refuses the change, naming it, as in pass 3. A schema entry's content is read in before anything uses it, so a definition can name a schema added earlier in the log.

## 26. Readers and new aspects

Readers work with the aspects they know. The system's own readers (routing, the composer, the planner, the inventory) read the root aspects through the typed view, as in pass 3. An aspect added later travels with the entries in every answer, with its schema, so a reader that knows it can read it; one that doesn't passes over it. A lookup may ask for any aspect by name (section 18); if the catalogue has none by that name, the answer simply holds none.

## 27. Still open after pass 4

- **Lenses** between major versions of a definition (and of any schema).
- **New kinds** of entry without code.
- **More than one catalogue**, aspects in change events, routing and stage, how long an answer may be kept and the listing as a copy, as in section 21.

## 28. Pass 5: more than one catalogue

The notes are clear that there is no single catalogue: "each works in collaboration with other catalogues", some for private use and some for public, joined by "a query protocol which allows redirection". Their example is git and Artifactory: one catalogue for the versions being worked on, another for the versions published. Pass 5 gives the system its second catalogue, the **workshop**, beside the **published** one:

- **A catalogue has a name** of its own, apart from the software that serves it.
- **A catalogue can link to another**, saying which addresses the other also holds and who may be sent there.
- **An answer can refer the asker on**, and the reader follows the referral and puts the answers together.

The workshop is where a new capability, or a recipe the planner makes, starts. Publishing it (moving it from the workshop to the published catalogue, on evidence and a human's word) is the next step, and the larger demo's story.

## 29. Names

A catalogue's address is `pkg:catalogue/<name>`: `pkg:catalogue/published`, `pkg:catalogue/workshop`. Every answer, listing, policy and change event carries it, and its version is that catalogue's log position, so `pkg:catalogue/published@28` says exactly where an answer came from.

The software that serves a catalogue keeps its own address (`pkg:amorphic/catalogue@0.1?lang=java`), which the address table routes and the inventory observes. One piece of software can serve any catalogue; which one it serves is how it is set up.

## 30. Links

A catalogue names another by an entry of a new kind, **catalogue**, addressed by the other's name, with a `link` aspect (definition `pkg:definition/catalogue@1.0`, part of the root from this pass):

```yaml
- entry: pkg:catalogue/workshop
  about: { description: Work in progress, not yet published. }
  link:
    covers: [ pkg:amorphic/pricing-calc, "pkg:outcome/*" ]
    callers: [ planner ]
```

- **`covers`** says which addresses the other catalogue may also hold: a capability (`pkg:amorphic/pricing-calc`, every version of it) or a whole kind (`pkg:outcome/*`).
- **`callers`** says who may be sent there. None given means anyone. The system's own tooling is always sent, since it sees every entry (section 10).

A link says nothing about where the other catalogue runs. A reader finds a catalogue by its name, the way it finds anything by its address. In the demo the app holds the workshop in-process.

## 31. Referrals

When a catalogue answers a lookup, it adds **`referrals`**: the names of the catalogues it links to whose `covers` match the address asked and whose `callers` allow the asker. The listing refers to every catalogue linked, since it is for tooling. A catalogue doesn't ask the others itself. It answers from its own entries and says where else to look, so a catalogue that is down never stops another from answering.

## 32. The reader follows

A reader that is given referrals asks each catalogue named the same lookup, follows any referrals those answers give in turn (never visiting a catalogue twice), and puts the answers together:

- **Entries** are all the entries given, each kept with the catalogue it came from.
- **The choice** is made again over everything given, by the same rules (spec 01), so a newer version in the workshop is chosen over an older published one for a caller sent there.
- **A referred catalogue that can't be reached**, or that the reader can't find by name, leaves the answer as the others gave it, with a warning saying what is missing. Its loss never stops the rest.

The reader's cache (section 12) holds the joined answer. It subscribes to every catalogue it has read from, and an event from any of them marks the answers its addresses touch. Its status names each catalogue it reads, with its version.

## 33. Who asks what, in pass 5

As in pass 3, with referrals: tooling follows every link, so the inventory, the governor and the planner see the workshop's entries in the listing; a caller follows the links that name it.

## 34. Still open after pass 5

- **Publishing**: moving an entry from the workshop to the published catalogue when the evidence and a human say so, and the planner adding its recipes to the workshop.
- **Routing a catalogue by name** in the address table, so the workshop can move like the published one.
- **Lenses**, new kinds, aspects in change events, routing and stage, how long an answer may be kept and the listing as a copy, as before.

## 35. Pass 6: the planner writes to the workshop

The planner's recipes start in the workshop. Pass 6 gives the planner a way to write there, gives links a second way to refer, and lets a reader say where each entry came from. Running a workshop recipe in shadow, and publishing, come next.

## 36. Links refer by use as well as by caller

A link may say **`uses`** beside `callers`: the uses (spec 01: serve, canary, shadow) for which anyone is sent on.

```yaml
- entry: pkg:catalogue/workshop
  link:
    covers: [ pkg:amorphic/pricing-calc, "pkg:outcome/*" ]
    callers: [ planner ]
    uses: [ shadow ]
```

A lookup is referred when its caller is in `callers`, or its use is in `uses`; with neither given, everyone is. So the planner sees the workshop for anything, and any caller sees it only to compare: a workshop recipe can run beside the published one, its result compared and never returned, while nothing in the workshop ever answers a caller. The entry's own visibility still applies on top: a recipe private to the planner can't be had to compare until its stage is widened to shadow.

## 37. Writing

A catalogue may accept **appends** from named writers; the workshop accepts them from the planner, and the published catalogue from no one (it is edited by hand). An append is a change like any other: it is checked by the same rules (its definition, its schemas, append only, contracts kept), becomes the next change in the log, and is announced to subscribers. One refused says why and changes nothing.

## 38. A recipe from a plan

The planner adds its recipe as a new version of the outcome: the next minor after the highest it can see in either catalogue (`pkg:outcome/quote@1.1` after `1.0`), private to the planner, with a new aspect **`plan`** naming the plan's address and the catalogue change it was made from (`pkg:schema/catalogue-plan@1.0`, in definition `pkg:definition/outcome@1.1`, part of the root from this pass). Each step keeps the version the plan chose (`planned`). The same plan already stored adds nothing: the planner is told the version that holds it.

## 39. Where an entry came from

A joined answer keeps each entry with the catalogue it came from (section 32). A reader can now say so: the inventory marks every version that came from a catalogue other than the one it reads first.

## 40. Still open after pass 6

- ~~**Running a workshop recipe in shadow**~~: done the same day (spec 04, section 10); in the demo a human widens it to shadow by hand, and the governor proposing that is next.
- **Publishing**, as before: the governor proposing it on evidence, a human approving, and the entry appended to the published catalogue.
- **Appends over the wire**, when a writer and the catalogue are apart; the workshop is in-process for now.
- **Routing a catalogue by name**, lenses and the rest, as before.

## 41. Pass 7: the governor proposes, and publishes

A recipe the planner adds to the workshop is proved in two moves, each a governor proposal a human approves:

- **Widen to shadow.** A recipe in the workshop, made from a plan, still private to the planner and newer than the recipe serving: the governor proposes widening it to stage shadow. Approved, a change setting its `visibility` is appended to the workshop, and it runs beside the served recipe on every request (spec 04, section 10).
- **Publish.** A recipe in the workshop at stage shadow, whose results have matched the served recipe's on enough requests with none differing: the governor proposes publishing it. Approved, it is appended to the published catalogue at stage everyone: the same address, recipe and plan. Callers ask for a major, so it serves from then on. The workshop's entry stays; where both catalogues hold an address, the published one's entry is the one read (section 32).
- **A result that differs holds both.** Any request where the shadow recipe's result differed holds it where it is, naming the results.

The moves are rules in the governor's table, like its moves of versions, and are looked at once no version needs moving.

## 42. Who may write

The published catalogue takes changes from the governor, and only for a proposal a human has approved; the workshop takes them from the planner and the governor. A person may still edit either by hand. When the published catalogue runs as its own service, a writer appends over the wire (`POST /changes`), checked by the same rules. A writer names itself; the catalogue trusts the name for now, as it trusts its network.

## 43. The listing carries outcomes

The governor now reads outcomes as well as capabilities, so the listing (section 11) carries every outcome's entry too, from every catalogue it refers to, each marked with the catalogue it came from.

## 44. The demo's stores

Both catalogues are written to as the demo runs, so the demo runs on copies kept in `.run/records/` until `./demo down`; the files in the repository are where they start. A hand edit goes to the running copy.

## 45. Wants and demands

18 December 2026, for slice 4 of the agent demo. An outcome may say what its result must satisfy, as clauses, whichever recipe gives it: the `wants` aspect (`pkg:definition/outcome@1.6`). Adding one can leave the recipe that serves short of its outcome. It goes on serving, and whoever reads the outcome can see that it falls short.

A **demand** is a version nobody has built: planned, with its contract, and a `demand` aspect saying which outcome it is for, the clause nothing ensures, the step it would follow, who owns the rules it encodes, the eval set it must pass and the cases that called for it. The root has the aspect's schema (`pkg:schema/catalogue-demand@1.0`). A catalogue that raises demands names the aspect in a version definition of its own, as one that wants costs does.


## 46. Permissions

18 December 2026, for slice 6 of the agent demo. Something run by others has an entry of its own (a language model, `pkg:model/<name>`), and a `permission` aspect on it says what it may be sent: for which uses (`eval`, `shadow`, `serve`), who signed, when, and on what terms.

```yaml
permission:
  uses: [eval, shadow]
  by: the head cook
  on: "2026-12-01"
  instead: { "pkg:schema/recipe@1.0": "pkg:schema/card@1.0 is unsigned" }
```

`instead` is the terms: in place of the first schema, only data satisfying the clause may be sent. A version's contract says what it needs to do its work and is the same whoever runs it, so the terms are kept apart from it, and put together with it when a plan is made (`Permission.on`). Two versions on different models then keep the same published contract, and a plan for one may need steps that a plan for the other doesn't. Terms may stand with no uses signed for.

The root holds the schema only (`pkg:schema/catalogue-permission@1.0`); a catalogue that keeps permissions names the aspect in a capability definition of its own.

## 47. Asked of somebody else

21 December 2026, for slice 1 of the pipeline demo's second act. An outcome may be somebody else's to meet: the `asked` aspect (`pkg:definition/outcome@1.7`) says who it is asked of, the day of the week it is expected if it is a weekly thing, and which outcome of ours rests on it. Such an outcome has no recipe, since how it is met is theirs, and so it is left out of the typed view's recipes. Its `expectation` holds as anybody's would.

In an expectation, a deadline's chase and give-up may each be a length of time after the start (`P1DT6H`) as well as a time of day. Every aspect already written means what it did. It may also have `milestones` (slice 2): what we should be told on the way, first to last, and how long before the day it is for; one may say `at-least`, how long they are given to answer from being asked, so that nobody is chased for something we asked for late. Being told moves an expectation along and never meets it.

## 48. What an outcome rests on

21 December 2026, for slice 1 of the pipeline demo's third act. An outcome may rest on others: the `rests` aspect (`pkg:definition/outcome@1.8`, read by `Rests` in `:expectation`) names them, says which of their cycles are meant (`same`, or `each-day` of the month this one is for), and how long this one needs once they are there. One that it could do without says what it `goes-on` with.

Each outcome names only those it rests on itself. Nothing holds the network that they make together: it is worked out by whoever asks.

## 49. Every way to call a version

24 December 2026, as the first step of [spec 09](09-answers-made-of-parts.md). A service may answer in more ways than one: with an envelope, and over plain REST as well. `access` has room for one way, so the rest go in an aspect of their own, `other-ways`:

```yaml
- entry: pkg:kitchen/bake@1.1
  access: { via: envelope }
  other-ways:
    ways:
      - via: adapter
        adapter:
          method: GET
          path: /bake
          query: { minutes: for }
          reply: { loaf: loaf }
          schema: pkg:schema/loaf@1.0
```

- **`access` is still the usual way,** and the one that routing uses. So nothing written before this changes, and a reader that knows only `access` works as it did.
- **Each other way is written as an `access` is.** An adapter lets our callers, who send envelopes, use a plain web API. So an entry with an adapter also says that the version answers over REST, at which path and with which fields. In the typed view, `speaks` gives what the caller needs to speak: `envelope` or `rest`.
- **They are ways to call a version across the network.** Whether it can run inside a program is in `placement`.
- **It is refused** when it has no ways in it, when the same way is there twice, or when there is no `access` to say which is the usual one.

An adapter can only describe a `GET` for now, so a REST API that needs a `POST` can't be listed yet.

The root has only the schema (`pkg:schema/catalogue-other-ways@1.0`). A catalogue that wants the aspect names it in a version definition of its own, as for a cost.

## 50. Places

24 December 2026, as the third step of [spec 10](10-recipes-instances-and-resources.md), which says what a place is for (section 8). A place is an entry, and so is each **kind** of place:

```yaml
- entry: pkg:definition/place.restaurant.kitchen@1.0
  place:
    description: One kitchen.
    inside: { region: place.region }
    close: true

- entry: pkg:place.restaurant.kitchen/main?region=paris
  about: { description: The first kitchen., owner: chef-paris }

- entry: pkg:place.region/paris
  about: { description: Our region in France. }
  inside: { places: [pkg:place.country/france] }
```

- **A kind says how the address of one is read.** `inside` lists the qualifiers, each with the kind of place that it names. An address has all of them, and no others, so one place has one address.
- **It says whether sharing one means being close.** Two things in one region are close to each other. Two things in one namespace may not be.
- **What else a place is inside goes in its entry.** Paris says once that it is in France, and nothing in Paris has to repeat it. A cluster can say that it is in several zones.
- **What is in a place that covers two others is surely in neither.** A cluster may be in two zones, and what runs in it is in one of them. The cluster doesn't say which. So to somebody who insists on one zone, it isn't known to be there. If both zones are in Paris, it is surely in Paris.
- **Any other places it is inside are worked out.** The kitchen above is in France, because it is in Paris. A place that turns out to be inside itself is refused.
- **What identifies a kind never changes.** A later version may change its description, or whether it means being close.

The root has three kinds that belong to no platform: `place.region`, `place.zone` and `place.computer`. A catalogue adds others, such as `place.country` above, with no change to the code.

**To find places,** leave out parts of the address:

| Search | Finds |
|---|---|
| `pkg:place.restaurant.kitchen/main` | Every kitchen called `main`, in any region |
| `pkg:place.restaurant/*` | Every place of the restaurant's own kinds |
| `pkg:place/*?region=paris` | Everything in Paris, whether its own address says so or not |

A search with a word that no kind of place uses is refused, because finding nothing would look like an answer.

**The listing carries them** (section 11), with the kinds that this catalogue adds, because the inventory compares them with what the platforms find. The root's kinds are left out, since every reader has them. Where two joined catalogues describe one place, the one read first counts. A lookup doesn't return places yet.

## 51. Recipes of parts

24 December 2026, as the first step of [the plan for recipes of parts](../history/parts-plan.md). [Spec 10](10-recipes-instances-and-resources.md), section 6, says what they are for. A recipe of parts makes something that stays, such as a service, and it may leave a part **open** for somebody to choose:

```yaml
- entry: pkg:recipe/over-rest@1.0
  about: { description: Puts a REST layer in front of a Java module., owner: platform-team }
  needs:
    parts:
      rest-layer: { is: "pkg:kitchen/rest-layer@1.0?lang=java" }   # exactly this version
      module: { any: { lang: java } }                              # left open: any Java module
    room: { memory: 64 MB, processors: 0.25 }                      # besides what the module needs
  front: { part: rest-layer, for: module, asked: rest }            # how what it makes is asked
  template: { name: pkg:template/container-service }               # how long to wait for one to start

- entry: pkg:recipe/larder-over-rest@1.0
  about: { description: "The larder, asked over REST." }
  fills: { recipe: pkg:recipe/over-rest@1.0, with: { module: "pkg:kitchen/larder@1.0?lang=java" } }
```

- **A recipe `needs` something, or it `fills` another.** It says which when it is added, and that never changes. A different one is a new version. So a recipe can't come to need itself, because everything it names was there before it.
- **One that says what it needs has an owner.** One that only fills another needn't have, because the system looks after it (spec 09, section 7).
- **`room` is what the recipe takes,** without whatever fills its open parts. That is added when they are filled. Memory is written in MB or GB, or in MiB or GiB.

- **`front` says that one part goes in front of another,** and how the two together are asked: `rest`, or `envelope`. So the recipe can be found by somebody who asks in that way. The part in front is an exact version, and the one behind it is left open. A recipe that fills another doesn't say it again. It was added a little later (`pkg:definition/recipe@1.1`), and never changes once it is written.
- **`access` says how something made from a filled recipe is called,** in the same words as for a version (section 49). The system works it out and writes it when the recipe is approved, for example `access: { via: adapter, adapter: { method: GET, path: /larder, query: { shelf: shelf } } }`. Only a recipe that fills one with a front can have it, it has to be the way that the front is asked, and it never changes. It came last (`pkg:definition/recipe@1.2`). Without it, nobody is sent to what the recipe makes.

**Only a module can fill a part left open.** A module is a version that can be picked up and used in other programs, and its entry says so:

```yaml
- entry: pkg:kitchen/larder@1.0?lang=java
  owner: { name: larder-team }
  contract: { request: pkg:schema/larder-request@1.0, ensures: { shelves: pkg:schema/shelves@1.0 is held } }
  module:
    starts: kitchen.Larder
    settings: { stock: The path of the stock list. }
    room: { memory: 64 MB, processors: 0.1 }
```

- **It says what it answers,** in the contract that it may already have, **where to start, and which settings it must be given.** In Java, `starts` names a class that is a `Starter` (in [`access`](../../framework/access/README.md)). Its owner's questions, and samples of its settings, are in the build, beside that class (spec 09, section 6).
- **The catalogue has what a setting is for, and never its value.** The stock list is in a different place on each computer, and some settings are private. Whoever starts it gives the values. One that is missing, or that the module doesn't have, is refused before anything is made, and the refusal doesn't repeat any value.
- **It has an owner,** who has to agree to a new way of reaching it.

`module` is like `cost`: the root has its schema, and a catalogue that wants it names it in a version definition of its own. `owner` is the aspect that two of the demos' catalogues have already.

**What fills a part is checked, and everything wrong is said at once.** It is refused if it isn't there, is withdrawn or isn't built yet, isn't what the recipe asks for (Python and not Java, say), isn't a module, doesn't say what it answers, or has no owner.

**A part that is withdrawn later leaves the recipe on record.** What was made from it last year can still be explained. But nobody can follow it now, and whoever asks is told why.

**The listing carries them** (section 11). As for places, a lookup doesn't return them yet, and a recipe in one catalogue can be filled from another that is joined to it. A recipe that is *added* can only name what is in its own catalogue.

## 52. What a version has to do

*Added 2 January 2027, with the user.*

A version names what something does, and a build is one way of doing it. Until now only builds had entries, so each carried a copy of the contract, and nothing said what the version itself was. When a contract turned out to leave something out, there was nowhere to show that it had been put right.

So a version may have an entry of its own, its **spec**:

```yaml
- entry: pkg:kitchen/bake@1.1
  spec: { description: "Dough in, bread out: baked, and golden." }
  contract:
    request: pkg:schema/bake-request@1.0
    requires: { dough: pkg:schema/dough@1.0 }
    ensures: { bread: "pkg:schema/bread@1.0 is baked, golden" }

- entry: pkg:kitchen/bake@1.1?oven=wood
  placement: { locations: [local] }
```

**The `spec` aspect is what makes it one.** The address alone can't, because a version that runs may have no qualifiers either. An entry is a spec from its first change or not at all. Its address has no qualifiers, since it is for every build of the version.

**A spec is never run.** Its definition has no placement and no access, so giving it one is refused. Nothing that is asked for resolves to it: a request for any `1.*` finds the newest version that somebody has built. The planner never plans with it.

**A build that gives no contract has its spec's.** The wood oven above ensures bread that is `baked, golden`. This also holds where the build is in one catalogue and the spec in another that is joined to it. A build may still give a contract of its own, which may ensure more than its spec and never less. So a catalogue with no specs reads as it always did.

**Both aspects are fixed once given.** A spec with a gap in it isn't edited. A later version closes the gap, and within a major it has to keep everything that the earlier one ensured.

**A lookup brings the spec with each build that it finds,** however few aspects were asked for, and a spec's own address finds it too. The listing carries them. When a spec is added, readers hear about each build of its version.

What a build says isn't evidence that it does it. Section 54 is how it is shown.

## 53. When a version has a known problem

*Added 2 January 2027, with the user.*

A spec can turn out to leave something out. What was built for it still works, and customers may be using it, so withdrawing it would be too much. But nothing new should be built on it. So its spec can be **deprecated**:

```yaml
- entry: pkg:kitchen/bake@1.0
  lifecycle: { deprecated: { why: It doesn't say how brown., use: pkg:kitchen/bake@1.1 } }
```

**It always says why, and what to use instead.** That has to be another spec of the same thing, in the same catalogue. Otherwise the change is refused.

| State of the spec | What is running | Anything new |
|---|---|---|
| In use | Carries on | May be chosen |
| **Deprecated** | Carries on | Isn't chosen, unless somebody asks for exactly that version or nothing else fits. It then comes with a warning |
| Withdrawn | Has to be replaced | Refused |

**The mark is on the spec, and holds for every build of it.** A build isn't deprecated by itself. If one build has a fault, that build is withdrawn, as before. A spec can be withdrawn too, and then so are all its builds.

**What each reader does about it:**

- **The resolver** prefers any other version that fits ([spec 01](01-consistent-addressing.md), section 7).
- **The Concierge** sends callers to one that is serving, with the warning. Otherwise it prefers another ([spec 07](07-the-concierge.md), section 4).
- **The planner** plans nothing new with it, even if it is running. If there would have been a plan with it, it says so.
- **The governor** doesn't bring one in, unless it has been shown to meet another. One that is on its way in when the mark arrives goes no further. One that answers everyone carries on, and so does an older one that is only there to be compared with.
- **The inventory** shows the mark beside each build.
- **A new recipe of parts** can't be made from one. A recipe made earlier can still be followed.

**Nobody sets a date.** It can go once nothing needs it, and the governor then proposes that (section 55). And a build that has been shown to meet a version that isn't deprecated doesn't count as deprecated itself (section 54).

## 54. What a build has shown that it meets

*Added 2 January 2027, with the user.*

What a build was made for and what it does can differ, both ways. One built for 1.0 may always have done what 1.1 asks. Another may have been built for 1.1 and get it wrong. So a spec may say how to find out: its **cases**, which are what to send, each with the right answer.

```yaml
- entry: pkg:kitchen/bake@1.1
  cases:
    address: pkg:evals/bake@1.1
    asks: pkg:schema/dough@1.0
    replies: pkg:schema/loaf@1.0
    cases:
      - { id: a roll, slice: small, ask: { grams: 50 }, answer: { bread: roll } }
      - { id: a big loaf, slice: large, ask: { grams: 900 }, answer: { bread: loaf, colour: golden } }
```

They can be in a file instead, `cases: { file: cases/bake-1.1.json }`. Readers are given what is in the file. The cases have an address and are an eval set ([spec 06](06-eval-runs-and-the-gate.md)). Like the contract, they are fixed once given.

**A build meets a spec if it gets every one of its cases right.** Agreeing with another build isn't proof, since both could be wrong. An answer may have more in it than the case asks for. An error is a wrong answer.

**Every running build is sent the cases of every spec of what it does,** whatever it was built for, and the results are recorded. So the build needs no change, and doesn't have to know that there is a spec. Withdrawn specs are left out.

- **A case must only ask.** It is sent to builds that customers are using, so it may never be something that changes anything.
- **It isn't evidence about customers' requests.** The answers go to nobody, and aren't counted among those that are compared.
- **A build that can't be reached has shown nothing.** It is sent them again later.

**What was shown belongs to the instance that showed it.** So a version meets a spec only if every instance of it that is running does. An instance that goes away and comes back shows it again, because something else may be there now.

**What each reader does with it:**

- **The inventory** gives the result for each instance (`shown`). If a build fails the spec that it was built for, that is a problem.
- **The planner** may rely on the newest spec that a running version has been shown to meet, and not only on the one it was built for. What the catalogue says of it stays as it was, so other versions aren't held to more.
- **The planner, the governor and the Concierge** don't count a build as deprecated if it meets a spec that isn't.

Only specs of the same major version count for this, since a build of another major is asked for differently.

**A build keeps its name.** One made for 1.0 that meets 1.1 is still a 1.0, and somebody who asks for exactly 1.1 isn't sent to it.

Something patched where it runs, with no stop that anybody saw, isn't asked to show it again. That needs each build to be known by its hash.

The cases are the aspect `cases` (`pkg:schema/catalogue-cases@1.0`, in `pkg:definition/spec@1.2`). `EvalSet` in `:expectation` sends and marks them, and `TestCases` in `:inventory-core` says which are still to be sent. Whoever knows how to call the versions sends them: in the pricing demo, that is the app.

## 55. How a spec gets better, and the old one goes

*Added 2 January 2027, with the user.*

A spec is found wanting when two builds both meet it and still give different answers. Then no test can say which is right, and neither can the system. What the governor does about that, from the first difference to the end of the old version:

1. **It offers the request as a test case.** When it holds because two versions differ, it says which requests no case asks, with both answers. It offers a few, those asked most often first.
2. **A person says which answer is right.** The version that is in use isn't right just because it is in use. They publish the next version of the spec, with the rule that was missing and that request among its cases, and deprecate the one before.
3. **Nothing answers a customer until it meets the newest spec.** That is the newest one of its major version that has cases and isn't deprecated or withdrawn. A build on its way in that gets one of them wrong is held, however often it has matched. One that hasn't been sent them yet is waited for. What already answers everyone carries on.
4. **Once nothing needs the old spec, the governor proposes withdrawing it.** That is when it is deprecated, nothing that runs was built for it, and everything that runs meets one that is in use. A person approves. It is looked at last, when there is nothing else to do, and checked again on approval.

**A higher number isn't a reason to change.** A build of a newer version is brought in only if what serves now doesn't meet that version already. Otherwise there has to be another reason, and the usual one is that **somebody asked for it**.

What they asked for is recorded as a decision, in their own words, with an address that says only what matters:

```json
{ "change": "instruction", "by": "sam", "why": "Bake with gas", "wanted": "pkg:kitchen/bake?oven=gas" }
```

From then on the governor brings in the newest build that fits it, whatever its number, and lets go of what doesn't fit. Each proposal on the way quotes their words. The last thing asked for is what counts. It gives nobody a way round the evidence: each step still has to earn its place, and still needs a person's approval.

The situations in the rules are `coming-in-misses-newest` and `old-spec-not-needed`, and the proposal is `withdraw-spec`. Without such rules, or without cases, the governor does as before.

## Decisions

2 January 2027, with the user:

- **The system offers the request that differed as a case, and a person gives the right answer.** What a person asked for is recorded, and each proposal quotes it, since a higher version number isn't a reason to change. Nothing answers a customer until it meets the newest spec, and an old spec that nothing needs is proposed for withdrawal (section 55).

- **A build shows that it meets a spec by getting its test cases right,** and may meet several. It keeps the name it was built under (section 54).
- **A spec with a known problem is deprecated.** What is running carries on, and nothing new is brought in for it. It says why, and what to use instead. Nobody sets a date (section 53).
- **A spec has versions of its own, apart from the builds.** A build may meet several of them. This takes up the note in [spec 01](01-consistent-addressing.md), section 5.

5 December 2026, with the user:

- **The governor proposes widening and publishing; a human approves each.** The published catalogue takes changes from the governor on an approval, in-process or over the wire (sections 41, 42).
- **Workshop recipes run in shadow before they are published.** A link refers by use as well as by caller, so anyone may be sent to the workshop to compare and only the planner to serve; publishing comes after the shadow evidence and a human's word (section 36). The other way, publishing first at stage shadow, was set aside: it puts a recipe in the published catalogue before any evidence for it.
- **A second catalogue, the workshop, joined by links and referrals.** A catalogue answers from its own entries and refers the asker on; the reader follows and joins the answers. Catalogues have names (`pkg:catalogue/<name>`) apart from the software serving them.
- **The definition in the catalogue next, then a second catalogue.** Definitions are entries, aspect schemas are schema entries, and a root is built in; a new major of a definition waits for lenses.
- **Entries made of aspects, and the catalogue as a log of changes.** The foundation for the rest: the catalogue's change number is that of the last change, not a hash of the whole content, so history is kept and every answer can be read back against it. The definition stored in the catalogue, and a second catalogue, build on it.

4 December 2026, with the user:

- **Pass 2 is lookups by address.** Readers ask and keep answers in a cache, rather than keep a copy of the whole catalogue; the copy kept in pass 1 is renamed the catalogue cache.
- **One change number, not one per entry.** Every answer carries the catalogue's change number; events name the addresses that changed. Plans already record the change number, and one clock is simpler than two.

1 December 2026, with the user:

- **The whole catalogue, for now.** One read returns all of it. The lookups that would replace it are written down (section 7), and moving to them is to be raised until it is done.
- **Copies and change events, built thin.** Readers keep a copy, re-read on start and when told of a change, and carry on with a stale copy if the catalogue can't be reached.
- **Append only, enforced.** The catalogue is append only with logical delete (withdrawn), so the current content is the catalogue as of now and its history is the catalogue as of earlier times. A change to the store that removes an address is refused, and the previous version is kept.
- **Tooling services read through their host.** In the demo the inventory and governor services read the catalogue from the app, the copy the app is using, so all three agree on the version.
