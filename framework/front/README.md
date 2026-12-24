# front: asking one of our modules over REST

A restaurant has a small program that knows what is in the larder. It runs inside the program that plans the menus, so only that program can ask it. Now the head waiter wants to ask it from a tablet, and the tablet only knows REST, a common way for programs to talk across a network.

This puts a REST layer in front of the larder. It is written once, and works for any **module**, which is a piece of a program that can be picked up and used in others. Something that changes how a program is asked, and nothing else, is called a **front**.

[`access`](../access/README.md) has an adapter, which is the other way round: it lets our programs use somebody else's REST service.

## Asking

Here are two modules behind the same layer. The larder is asked which shelf, and some scales are given a list of things to weigh:

```text
GET /larder?shelf=top
    200 {"shelf":"top","has":["flour","jam"]}
GET /larder?shelf=cellar
    400 {"error":"there is no shelf called cellar"}
POST /scales {"things":[{"name":"flour","grams":500},{"name":"butter","grams":62.5}]}
    200 {"grams":562.5}
```

- **Nobody wrote anything for either of them.** How each is asked is worked out from the description of its request, called its schema. If that is only pieces of text, it fits in a web address. Otherwise it is sent as a body.
- **When the module says no,** the caller gets the module's own reason.
- **If the module breaks,** the caller gets a 500, which can't be mistaken for an answer. It isn't told how it broke, because that may show something private.

## Is it the same?

The layer must give the larder's own answers. Whoever owns the larder keeps a list of questions beside it, in `questions.yaml`. Some of them are ones that it should refuse:

```yaml
questions:
  - ask: { shelf: top }
  - ask: { shelf: cellar }
    refused: true
```

If the larder needs to be told anything, such as where its stock list is, the owner keeps a sample of that there too.

Each question is asked twice: once of the larder itself, and once through the layer. Here is a good layer, and one that was broken on purpose:

```text
a good one: 6 of 6 the same
a bad one:  5 of 6 the same
    asked {"shelf":"top"}
        directly:   answered {"shelf":"top","has":["flour","jam"]}
        through it: answered {"shelf":"top","has":["flour"]}
```

It passes only if every answer is the same, and the larder answered and refused as its owner said it would.

## Before you use it

- **It opens a door.** Anybody who can reach it can ask, and nothing here checks who is calling. The module's owner should know that before agreeing.
- **Only for a module that looks something up, or works something out.** The test asks everything twice, and programs may repeat a web address without being told to. That is no way to order the fish.
- **The caller gets the answer, and nothing that came with it.** A reply inside our system can also say who gave it, and what was wrong with the data. The test says what is left out.

It can be part of a program, as here, or a program of its own with the module inside. [`making`](../making/README.md) proposes that to the people it concerns, and starts it once they agree.

## Where to look

| | |
|---|---|
| `RestFront` | The REST layer |
| `RestForm` | How a request is asked, worked out from its schema |
| `Questions`, `FrontCheck` | The owner's questions and samples, and whether both answers were the same |
| `Serve` | The REST layer as a program of its own. Only the computer it runs on can reach it |
| `Starter`, in [`access`](../access/README.md) | What a module written in Java has, so that any program can start it |
| [`ReadmeTest`](src/test/java/dev/amorphic/front/ReadmeTest.java) | The examples above, checked each time the tests run |

- **The rules in full:** [spec 02, section 7](../../docs/specs/02-envelope-and-uniform-access.md)
- **Next:** [making](../making/README.md), which finds the recipe that puts the two together, and asks the people it concerns
