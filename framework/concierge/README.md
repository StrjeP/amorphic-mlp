# concierge: which one should I use?

Ask a hotel's concierge for a play tonight, and they don't perform it. They know what is on and what still has seats, and they tell you which door to go to.

This part does the same for a program. The [catalogue](../catalogue/README.md) knows every version there has ever been. The [inventory](../inventory-core/README.md) knows which are running now. The Concierge puts the two together for whoever is asking, and says which one to use, where it is, and why. The caller then goes there itself.

## Asking for an oven

A kitchen has three ovens. The electric one on the wall does the baking. The old gas one in the cellar did it before, and is still on. A newer electric one in the corner is being tried out beside the one on the wall. Here are three questions, each with the answer below it:

```text
pkg:kitchen/bake
    use pkg:kitchen/bake@1.1?oven=electric at http://wall: it is the one serving now
    pkg:kitchen/bake@1.2?oven=electric is on trial, as the shadow
    pkg:kitchen/bake@1.0?oven=gas would do too, but pkg:kitchen/bake@1.1?oven=electric is the one serving now

pkg:kitchen/bake?oven=gas
    use pkg:kitchen/bake@1.0?oven=gas at http://cellar: it is the only one running that meets the request
    pkg:kitchen/bake@1.1?oven=electric is the one serving now, but has oven=electric, not gas
    pkg:kitchen/bake@1.2?oven=electric has oven=electric, not gas

pkg:kitchen/bake@1.2
    no: nothing that can be used now meets pkg:kitchen/bake@1.2
    pkg:kitchen/bake@1.0?oven=gas isn't version 1.2
    pkg:kitchen/bake@1.1?oven=electric is the one serving now, but isn't version 1.2
    pkg:kitchen/bake@1.2?oven=electric is on trial, as the shadow
```

- **The best isn't the newest.** Whoever just wants something baked is sent to the oven that has the job now.
- **An old version is a good answer to the right question.** Somebody who needs gas gets the gas oven, for as long as it is on.
- **A version on trial isn't offered,** even to somebody who asks for it by name. Otherwise callers would reach it before anybody had approved it.
- **A no is an answer too.** It gives a reason for every version, and never quietly offers something else.

It keeps a record of each answer: who asked, for what, and where they were sent. Before the gas oven is taken away, that shows who still needs it.

## Saying how you will ask

Which oven bakes is one thing. How you ask it is another. Programs here send their requests in the framework's own form, an **envelope**. Many others use **REST**, a common way for programs to talk across a network. A caller can say which of the two it uses, and is only sent somewhere that understands it.

Here somebody who uses REST asks a kitchen whose only oven takes envelopes:

```text
pkg:kitchen/bake, asked over REST
    no: nothing that can be used now meets pkg:kitchen/bake, asked over REST
    pkg:kitchen/bake@1.1?oven=electric is the one serving now, but can only be asked with an envelope
    it could be pkg:kitchen/bake@1.1?oven=electric at http://wall, behind something that is asked over REST and passes it on with an envelope
```

The oven can do the work, and only the way of asking is wrong. So the last line says what could be put together: the same oven, with a part in front that translates. It is only a suggestion, and nothing is started. If the catalogue has a recipe for such a part, the line names it, and [`making`](../making/README.md) can have it tested, proposed and started. After that, whoever asks over REST is sent to it. If no oven could do the work, there would be no such line, since a part in front can't change who bakes.

## The nearest one

The same dish may be made in two cities. That is one version, running twice, and each of the two is an **instance** of it. A caller can say where it is, and it is sent to the instance nearest to it.

Here a restaurant makes lasagne in London and in Paris, and four people ask for it:

```text
from London
    use pkg:kitchen/lasagne@1.1 at http://london: it is the one serving now, and it is near, in pkg:place.region/london

from Paris
    use pkg:kitchen/lasagne@1.1 at http://paris: it is the one serving now, and it is near, in pkg:place.region/paris

from London, when London has closed
    use pkg:kitchen/lasagne@1.1 at http://paris: it is the one serving now, though it isn't near

from London, when London has closed and only London will do
    no: nothing that can be used now meets pkg:kitchen/lasagne, in pkg:place.region/london
    pkg:kitchen/lasagne@1.1 is the one serving now, but isn't in pkg:place.region/london
```

- **What comes first, and then where.** A newer or older lasagne round the corner is never chosen because it is near.
- **Near means in the same place.** Two things in one computer, one zone or one city are near each other, and the smaller the place they share, the nearer they are. Nobody measures a distance. The catalogue says which kinds of place count.
- **"Near" is a wish, and "only" is a rule.** With a wish, somewhere further away will do. With a rule, the answer is no, even if nobody knows where the thing is.

Where each instance is comes from [the inventory](../inventory-core/README.md), which is told by whatever runs it.

## Things change

Directions are true when they are given. An oven may be switched off a minute later, so a caller checks that who answers is who it was sent to, and asks again if not.

## Where to look

| | |
|---|---|
| `Concierge`, `Request` | Asking, and saying how you will ask and where you are |
| `Answer` | Directions, a no, or that it can't tell because it couldn't find out what is running |
| `Suggestion` | Two parts that would meet a request together, and the recipe for it if there is one |
| `Accept` | How far a caller will let the system go: `single`, `running`, `known` or `new` |
| `Choice` | The rules for choosing, in order |
| `Nearby` | Where things are, and which are near each other |
| `History` | What has served before, and so isn't on trial. Whoever uses the Concierge supplies it |
| `Asked` | One line of the record |
| [`ReadmeTest`](src/test/java/dev/amorphic/concierge/ReadmeTest.java) | The examples above, checked each time the tests run |

- **See it working:** `./pricing-demo ask python 100`, in [the pricing demo](../../demos/pricing/docs/details.md#asking-for-a-version)
- **The rules in full:** [spec 07](../../docs/specs/07-the-concierge.md)
