# Spec 02: Envelope and Uniform Access

**Status:** pass 1, settled 23 November 2026. Drafted by Claude from the notes below and the slice 2 decisions, then settled with the user; the decisions are listed at the end.

**Pass 1** is the general spec: no language, no framework. Pass 2 is the JVM build, which is slice 2 of the walking skeleton in `amorphic-mlp` (`docs/history/walking-skeleton-plan.md`).

**Sources:** *Envelope Evolved* (unpublished note), *The Envelope Evolved 1* (unpublished note), *Short note - contract for content not for structure* (unpublished note), *Envelope a simple paradigm to allow type two decisions for interactions* (unpublished note), *Uniform Access proposed API* (unpublished note), *Motivations behind Uniform Access* (unpublished note). Builds on [spec 01](01-consistent-addressing.md).

---

## 1. Purpose

Parts of a system need to talk to each other without being welded together by the shape of what they say. The usual envelope (a header and one typed payload) works well for one purpose, but each extra purpose (security, tracing, ownership) ends up as loose text in the header or forced into every payload. Either way, producers and consumers end up releasing in lock step.

The envelope here is **composed of aspects**. Each aspect describes itself and evolves on its own, so the contract is for the *content*, not the *structure*. The box keeps its shape; what's inside changes.

**Uniform access** is the other half: one way to ask for something, whatever is behind it and wherever it runs. The caller says *what*; the platform decides *how*. So moving a part from in-process to remote, or behind an adapter, doesn't change the caller.

## 2. Terms

| Term | Meaning |
|---|---|
| **Envelope** | A message: a small header plus a set of aspects. |
| **Header** | The few things every envelope has: its id and its primary purpose. The hub the aspects hang from. |
| **Primary purpose** | The address of the envelope's own specification: what kind of envelope this is, and so which aspects it must contain. Like a customs or "handle with care" label: it lets anything on the way route and filter with confidence, without opening the rest. |
| **Aspect** | One self-describing part of the envelope, from one domain and governed by that domain: the primary aspect, causation, and later identity, integrity, telemetry. Each names its schema by address. |
| **Primary aspect** | The aspect that carries what the envelope is for: in a request, what is asked; in a reply, the result or the error. Named `primary`. It is a peer of the other aspects, not a body the rest wrap: the purpose says it must be there, and its schema says what it holds. |
| **Schema** | The specification of an aspect's content. An addressed asset (spec 01), found by resolving its address. |
| **Causation** | The aspect that says what caused this envelope: the ids of the requests or envelopes it follows from. The thread that later links to a topology record. |
| **Invoke** | The one operation of uniform access: send a request envelope to an address, get a reply envelope back. |
| **Binding** | How an address is reached right now (spec 01: a handle beside the address). Local, remote or adapter. |
| **Adapter** | A binding that wraps something that doesn't speak the envelope, mapping aspects onto its own API and back. |

## 3. The envelope

An envelope is a header plus aspects. Nothing else sits at the top level, so nothing can creep in as loose text.

- **Header:** `id` (unique per envelope) and `purpose` (an address, section 4).
- **Aspects:** a set, keyed by name. Each aspect has a `schema` (an address) and a `body` (its content, in whatever form the schema describes).

**Self-describing.** A consumer reads the header and the list of aspects, and opens only the aspects it understands. It never has to read, or even be able to read, the others. So a new aspect can be added without releasing every consumer.

**Nesting.** An aspect's body can itself be an envelope (nesting dolls). Pass 1 allows it and doesn't use it.

**A reply is an envelope too.** Its causation names the request it answers. A failure is a reply whose primary aspect is an error under its own schema, not a different kind of message.

## 4. Primary purpose

The purpose names the envelope's specification, which says which aspects must be present. Two in pass 1:

| Purpose | Must contain |
|---|---|
| `pkg:envelope/request@1.0` | `primary`, `causation` |
| `pkg:envelope/reply@1.0` | `primary` (a result or an error), `causation` (the request's id) |

An envelope may carry more aspects than its purpose requires; consumers ignore what they don't know.

**What is being asked for** isn't in the purpose. The primary aspect's schema says what the operation is (for example `pkg:schema/greeting-request@1.0`), and the address passed to `invoke` says which capability should do it (section 6).

## 5. The JSON form

Pass 1 has one wire form, JSON, with addresses as canonical text (spec 01), read and written at the edges.

```json
{
  "id": "e-7f3a",
  "purpose": "pkg:envelope/request@1.0",
  "aspects": {
    "primary":   { "schema": "pkg:schema/greeting-request@1.0", "body": { "name": "Ada" } },
    "causation": { "schema": "pkg:schema/causation@1.0",        "body": { "causedBy": ["r-0042"] } }
  }
}
```

And its reply:

```json
{
  "id": "e-7f3b",
  "purpose": "pkg:envelope/reply@1.0",
  "aspects": {
    "primary":   { "schema": "pkg:schema/greeting-reply@1.0", "body": { "text": "Hello, Ada" } },
    "causation": { "schema": "pkg:schema/causation@1.0",      "body": { "causedBy": ["e-7f3a"] } }
  }
}
```

## 6. Uniform access

One operation: **invoke(address, request envelope) → reply envelope**.

- The **address** is what the caller asks for, at any rung (spec 01): a capability, a range, an exact implementation. Resolving it, and choosing the binding, is the platform's job, per caller.
- The **request envelope** says what to do (the primary aspect) and why it is happening (causation).
- The **reply envelope** says what happened.

The notes split an API into three concerns, and uniform access keeps them apart:

| Concern | Where it lives here |
|---|---|
| **Operation contract**: inputs and outcome, success and failure | the primary aspects' schemas |
| **Communication contract**: request/reply, event, RPC | `invoke` (pass 1 has request/reply only) |
| **Deployment details**: where and how it is reached | the binding, late bound, beside the address |

So the same operation can be reached in different ways without the caller or the primary aspect changing.

## 7. Bindings

| Binding | What it does |
|---|---|
| **Local** | Hands the envelope to a handler in the same process. |
| **Remote** | Sends the envelope to a service that speaks it (pass 1: HTTP `POST /invoke`, JSON). |
| **Adapter** | Reaches a service that doesn't speak the envelope: maps the primary aspect onto that service's API (method, path, parameters) and its response back into a reply. Its errors become error replies. |

The adapter is how an existing service joins without being rewritten. It costs something (mapping, and an extra step), so it **records how long it takes** and how much of that was the service itself. That is the evidence a later story uses to propose going native.

The timings are kept by the binding and handed to evidence; they aren't part of the reply envelope. A telemetry aspect comes later (section 9).

### The other way round: a front

*Added 24 December 2026, with [the plan for recipes of parts](../history/parts-plan.md).* An adapter lets our callers use a service that only speaks REST. A **front** lets a caller that only speaks REST use one of our modules. One front, [`front`](../../framework/front/README.md), works for any handler, and there is nothing to write for each.

| The request's schema | It is asked with |
|---|---|
| Only pieces of text | A web address: `GET /larder?shelf=top` |
| Anything else, or a schema that doesn't list its parts | A body: `POST /scales`, with JSON |

| The caller gets | When |
|---|---|
| 200, and the body of the reply's primary aspect | The module answered |
| 400, and `error` with the module's own reason | The module refused |
| 400, and `error` | What was sent can't be read, such as a name given twice. It isn't guessed at |
| 404, 405 or 413 | Wrong address, wrong method, or more than a million bytes |
| 500, and no details | The module broke. The details may be private, so they are only written to the front's own log |

- **The front doesn't check a request against its schema.** The module decides what it refuses. If the front refused things too, the two might not agree.
- **The other aspects of a reply aren't passed on,** such as who answered, and what is known about the quality of the data. The test of a front (spec 09, section 6) says which were left out.
- **It is for modules that look something up or work something out.** A web address may be asked again by any program between the caller and the module, so asking must not change anything.
- **It doesn't know who is asking.** Anybody who can reach it can use it.
- **It can be a program of its own,** with the module inside it. Then it also answers `/health`, and `/meta` with what it is and what is in it ([spec 03](03-topology.md), section 5), so a module can't be asked at those two addresses. It listens only to the computer that it runs on. It is told what to run on its standard input, and not on its command line, which others on the computer can read and where a setting could be a password.

## 8. Schemas

A schema is an addressed asset, resolved like anything else: `pkg:schema/greeting-request@1.0`. Where schemas are stored is a binding detail. Pass 1 keeps them as files listed in the catalogue; a registry (such as Apicurio) can sit behind the same addresses later.

Pass 1 names and resolves schemas; it doesn't validate bodies against them at run time.

## 9. Out of scope for pass 1

- The wider request model from the notes: Context (environment, expectations, authority) and Activity (state, task, outcome).
- Identity, authority and integrity aspects (signing), and a telemetry aspect (timings carried in the envelope).
- Communication styles other than request/reply: events, streams, non-blocking work.
- Replies that are work proposals (several options with their costs).
- Lenses: mapping between schema versions or domains.
- Using nesting.
- Wire forms other than JSON.
- Validating aspect bodies against their schemas.

## Decisions

23 November 2026, for walking-skeleton slice 2 (from the plan):

- **JSON** envelope, with addresses as canonical text.
- **Schemas** are addressed assets, kept as files in the catalogue for now; a registry is optional, later.
- **Native and adapter:** a service may speak the envelope natively or be reached through an adapter; the adapter records timings.

23 November 2026, with the user:

- **Shape:** a header (id, purpose) plus named aspects, each with its own schema, as in the notes. The purpose is the envelope's own specification, not the capability asked for.
- **Timings:** kept by the binding and handed to evidence. A telemetry aspect is noted for later.

1 December 2026, with the user:

- **The primary aspect, not a payload.** The aspect carrying what the envelope is for is the *primary aspect*, `primary` on the wire, replacing `payload`. "Payload" brings back the usual envelope of section 1 (one typed body, everything else wrapping); here every aspect is a peer and one is primary, as the purpose is the primary label on the header.
