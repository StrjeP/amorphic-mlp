# Spec 03: Topology

**Status:** pass 1, settled 24 November 2026. Drafted by Claude from the note below and the slice 3 decisions, then settled with the user; the decisions are listed at the end.

**Pass 1** is the general spec: no language, no framework. Pass 2 is the JVM build, which is slice 3 of the walking skeleton in `amorphic-mlp` (`docs/history/walking-skeleton-plan.md`).

**Sources:** *Framework to manage processing through the use of topologies* (unpublished note). Builds on [spec 01](01-consistent-addressing.md) (instances, identity and handles) and [spec 02](02-envelope-and-uniform-access.md) (causation, aspects).

---

## 1. Purpose

Each call is routed to whatever is best right now: the platform resolves an address, picks a binding, and something answers. That flexibility is the point, but on its own it leaves no trace of what actually ran. When an answer turns out wrong, nobody can say which instance gave it, and nobody can run it again on exactly the same resources.

A **topology** is the fixed record of the resources an activity used: which addresses were asked for, what they resolved to, how each was reached, and which instance answered. It works like a prepared query beside an ad hoc one. The ad hoc call resolves the best route each time; the topology keeps what that route was, so it can be trusted and repeated.

Topologies are never changed once written, in the way a bank's transactions are fixed while the balance moves. Because the records can't change, what is built from them (evidence, a list of affected results) can be trusted.

## 2. Terms

| Term | Meaning |
|---|---|
| **Topology** | The resolved shape of one activity: its roles, each with what was asked for, what it resolved to, the binding, and the instance that answered; plus the caller. Fixed once written. |
| **Role** | One part an instance plays in an activity: in pass 1, serve (its answer is used; called champion until 11 December 2026), shadow (compared, not used) or canary (a share of traffic). In words this is the **use**, as in lookups and visibility (`docs/terminology.md` §7). |
| **Call record** | One line per call, naming the call's envelope, the routing generation, and the topology it ran on. Many calls share one topology. |
| **Declared instance** | An instance the system has allocated an identity to, ahead of it appearing: its identity, what it realises, and its handle. |
| **Undeclared instance** | Something that answered without being declared first. Allowed only where the catalogue says so, and never given a made-up identity. |
| **Handshake** | Asking a service who it is, and checking that against what the routing and the declarations expect. |

## 3. The topology

A topology holds:

- **the caller:** the instance that made the call (in the demo, the app);
- **the roles,** each with:
  - the **requested** address (any rung, spec 01);
  - the **resolved** address (what the resolver chose);
  - the **binding** (local, remote or adapter, with its handle);
  - the **instance** that answered (section 5).

Nothing that changes from call to call goes in it: no timestamps, inputs or results. Nor does the routing generation: a topology is the resources a call used, and the generation is only when the routing was decided. Those belong to the call record and to evidence.

**Identity: a hash of the content.** A topology's identity is a hash of its canonical form (its content written in one exact way, so the same topology always hashes the same). Calls that ran on the same shape share one topology. A change anywhere in the shape (a new instance, a different binding) gives a new topology. A routing change that leaves the shape alone (moving the tooling, say) keeps the same topology, and going back to an earlier shape finds the earlier topology again.

**Address.** A topology is addressed like anything else: kind `topology`, named after what it served, with the hash as a qualifier:

```
pkg:topology/pricing-calc?hash=5f2c1a9e…
```

- Broadening it to `pkg:topology/pricing-calc` asks for every topology pricing-calc has run on.
- A topology is looked up by its exact address. It isn't resolved by best match: there is nothing to choose between.
- In pass 1 the name is the capability. Once activities are composed of several steps, it becomes the outcome (for example `quote`), and the topology covers the whole run.
- *Later:* the hash as a version under a second version scheme (`pkg:topology/pricing-calc@#5f2c1a9e…`), when spec 01 adds one.

## 4. Call records

Each call writes one record:

- the **envelope id** of its request (spec 02),
- its **causedBy** (from the causation aspect),
- the **routing generation** in force,
- the **topology's address**,
- **when** it ran.

This is how causation links to the topology: the record names the envelope, so nothing extra rides in the envelope. From any call you can reach the topology it ran on; from any topology, every call that ran on it.

## 5. Instances

**Declared before they appear.** Following spec 01 (identity is assigned by whoever deploys a thing), the system allocates an identity when it declares an instance, not when the instance turns up. A declaration says:

- `address`, stamped on for life: `pkg:instance/<name>` (spec 01, section 8; `identity:` with a plain name, as declared before, is still read);
- `realises`, the logical address it is an instance of;
- `handle`, how it is reached now (a binding URL).

Two instances can share a handle at different times, for example two versions deployed one after the other behind the same URL. They are still two instances. The other way round, one version can have several instances, each with a handle of its own ([spec 10](10-recipes-instances-and-resources.md), section 3).

**Appearing undeclared.** A catalogue may accept things that appear first and register after, or it may not (`accept-undeclared`). Where it does, the instance is recorded as undeclared, with whatever it reported about itself. Where it doesn't, the routing that needs it is refused. Either way, a URL is never used as an identity: a URL is a location, not an identity.

**An in-process part** is a part of its host instance (spec 01): `pkg:instance/<part>?host=<host's name>`, the part's name carrying its version. Parts go one level deep.

**Text form.** An instance is written as a small JSON object holding two addresses, its own and the one it realises:

```json
{ "address": "pkg:instance/java-pricing-2.1", "realises": "pkg:amorphic/pricing-calc@2.1?lang=java" }
```

A part's host is in its address. The same object is the body of the `instance` aspect (section 6), under `pkg:schema/instance@1.1`, and what `GET /meta` answers.

**Read both ways** (20 December 2026). Before instances had addresses the object was `{ "identity", "realises", "host" }` under `pkg:schema/instance@1.0`, with `host` the host's identity and a part named `<host>/<part>`. It is still read, as the same instance: `java-pricing-2.1` is `pkg:instance/java-pricing-2.1`. Nothing recorded is rewritten, and a topology read back keeps the address it was recorded with, which its call records name, even though its content is now read into the newer form.

## 6. The handshake

Routing says where a call should go; the handshake checks that what is there is what was meant. Without it, a leftover 2.0 behind the URL the table now gives to 2.1 would quietly answer as 2.1.

- **A service says who it is.** It answers `GET /meta` with its instance (section 5): its identity, and what it realises, taken from its own code, so it can't claim a version it isn't.
- **What is made from a recipe of parts is told what it is,** by the command that starts it ([spec 09](09-answers-made-of-parts.md), section 6), because no code of its own is written for it. It answers with its `parts` too. It is as right as the command is, which starts only the files it was told belong to each version.
- **When routing changes, and at startup,** the caller asks each remote role who it is, and checks that it realises the routed address and is declared for that handle. A mismatch refuses the routing, naming both sides, for example: "routed to `pricing-calc@2.1`, but `http://java-pricing:8080` is `java-pricing-2.0`, which runs `pricing-calc@2.0`". Nothing falls back silently (spec 01, section 7).
- **On every call, where the service speaks the envelope,** its reply carries an `instance` aspect (spec 02 allows extra aspects). The topology records who actually answered, not who was expected. If something is swapped between calls, the next call runs on a different topology, so evidence keeps the two apart.
- **Through an adapter,** the service can't add an aspect, so it gets the handshake only.

## 7. Storage

Topologies and call records are **appended, never changed**. Pass 1 keeps them in one file of JSON lines: each topology is written once, the first time it is seen, and each call every time. The file outlives the process, so a topology's address still resolves after a restart.

Where records are stored is a binding detail, as for schemas (spec 02). A database or an event log can sit behind the same addresses later.

## 8. What topologies make possible

- **Evidence by topology.** Comparisons are counted per topology rather than per address pair, so evidence knows exactly which instances it is about. A mismatch can show the topology behind it.
- **Finding what a defect touched.** When an instance is found to be wrong, every topology it appears in, and so every call that ran on it, can be listed.
- **Replaying exactly.** A call can be run again on the same resources, as long as they still exist.
- **Staying on what you trust.** A caller that pins a topology keeps getting the same resources while others move on (spec 01, per-caller resolution).

Pass 1 builds the first; it makes the others possible but doesn't build them.

## 9. Out of scope for pass 1

- Replaying a call from its topology, and listing everything a defective instance produced.
- Pinning a caller to a topology.
- Services registering themselves, metadata beyond identity and realises, and a lifecycle state machine for instances (including unmanaged and not deployed).
- Registering a concept with its ownership and governance before any specification or instance exists.
- The hash as a version scheme (spec 01, section 10), and a text address form for instances.
- Carrying the topology's address in the envelope.
- Storage other than an append-only file, and pruning or rotating it.
- Signing topologies so they can be trusted across systems.

## Decisions

23 November 2026, for walking-skeleton slice 3 (from the plan):

- **Storage:** an append-only file of JSON lines, so a fixed record outlives the process.
- **Identity and address:** a hash of the topology's content; addressed as `pkg:topology/<name>?hash=<hash>`. The hash as a version scheme is for later.
- **Instances in text:** a small JSON object (identity, realises, host), not a new address syntax.
- **Declared instances:** identity is allocated when an instance is declared, ahead of it appearing. Appearing undeclared is allowed only where the catalogue accepts it, and is recorded as undeclared.
- **Handshake:** services report themselves on `/meta`; routing is checked when it changes and refused on a mismatch; envelope replies carry an `instance` aspect so every call records who answered.

24 November 2026, with the user:

- **The generation is not in the hash.** A topology is the resources a call used; the routing generation goes in the call record. So a routing change that leaves the shape alone keeps the same topology, and an earlier shape is found again.
