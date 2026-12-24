# access and envelope: one way to call anything

A step may be part of the same program today, and a service across the network tomorrow. If its callers had to know which, every move would mean changing all of them. So everything is called in one way, and everything is sent in one shape.

- **`envelope`** is the shape: what a request and a reply look like.
- **`access`** is the calling: it takes an envelope to a step, wherever that is, and brings back the reply.

## What a request looks like

```json
{
  "id": "e-1",
  "purpose": "pkg:envelope/request@1.0",
  "aspects": {
    "primary": {
      "schema": "pkg:schema/bake-request@1.0",
      "body": { "minutes": 40 }
    },
    "causation": {
      "schema": "pkg:schema/causation@1.0",
      "body": { "causedBy": [] }
    }
  }
}
```

Like a paper envelope, the outside says little: an `id`, and whether it is a request or a reply. The rest is in named parts, called **aspects**. Each says which **schema** it follows, which is the description of its shape.

Two aspects are always there. `primary` is what is being asked. `causation` names whatever led to this request, so any answer can be traced back to where it began. Others can be added, such as who answered, and a program that doesn't know one can ignore it.

## Sending it

Here is that request sent to an oven in three places, and then one that asks for too long:

```text
in the same program:                baked for 40 minutes
across the network:                 baked for 40 minutes
a web service that isn't ours:      baked for 40 minutes
asked for 90 minutes:               error: that would burn it
```

The caller did the same thing each time. Only one object, called a **binding**, knows where the oven is:

- **In the same program,** it is an ordinary call.
- **Across the network,** the envelope is sent as it is.
- **A web service that isn't ours** has never heard of envelopes, so an **adapter** translates each way.

When a step can't do what it was asked, that comes back as a reply too, with the reason. It is different from not being able to reach the step at all.

## Where to look

| | |
|---|---|
| `Envelope`, `Aspect`, `EnvelopeJson` | Building an envelope, and reading and writing it |
| `Quality`, `InstanceRef` | Two useful aspects: what was checked, and who answered |
| `Invoker` | The one way to call |
| `LocalBinding`, `RemoteBinding`, `AdapterBinding` | The three places above |
| `Starter` | How a step is started, if any program may pick it up and use it |
| [`ReadmeTest`](src/test/java/dev/amorphic/access/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pricing-demo tour`, where the pricing step moves from a service of its own into the program that calls it
- **The rules in full:** [spec 02](../../docs/specs/02-envelope-and-uniform-access.md)
- **Next:** [topology](../topology/README.md), which records who answered
