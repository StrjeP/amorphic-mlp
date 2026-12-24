# Recipes of parts: Plan

**Status: finished, 24 December 2026.** Drafted by Claude, and settled with the user the same day. All four steps are built, in the framework only. This is the last step of [spec 10](../specs/10-recipes-instances-and-resources.md), section 10, and the next step of [spec 09](../specs/09-answers-made-of-parts.md), section 10.

## Intention

A restaurant has a small program that knows what is in the larder. It is written in Java, and it runs inside the program that plans the menus. Now the head waiter wants to ask it too, from a tablet. The tablet can only ask over REST, a common way for programs to talk across a network.

Today our system says no, and says what would help: the larder program, with something in front of it that is asked over REST. It goes no further. Afterwards, it can answer four questions:

1. **Is there a recipe for that?** One is written once, for any Java module, with the module left open. A **module** is a piece of a program that does one job.
2. **Would it be right?** The larder is asked directly, and through the REST layer, and the answers must be the same.
3. **Who has to agree, and what will it take?** The waiter, who asked for it, and whoever owns the larder program.
4. **What was made from this recipe?** So that when a fault is found in the REST layer, everything made from it can be found and made again.

## What you would see

A sketch. The names and the layout are only suggestions, and so are the amounts:

```text
Nothing running can answer pkg:kitchen/larder over REST.
It could be made, from a recipe that is known:

  pkg:recipe/over-rest@1.0           a REST layer, by platform-team
    filled with pkg:kitchen/larder@1.0?lang=java, by larder-team

  asked the same questions           12 of 12 the same as the larder itself
  needs                              128 MB of memory, and up to a minute to start

  waiting for   head waiter          who would own it, and pay for it
                larder-team          whose program could be asked in a new way
```

## What was tried

On 24 December 2026, with a REST layer of about 50 lines that was thrown away afterwards. It was put in front of two pieces of the pricing app: `positions`, which lists what an account holds, and `sum`, which adds up amounts. No demo was changed.

| Asked | Found | So |
|---|---|---|
| **Can one REST layer serve different modules?** | Yes. It was given each module and the form of its request, and has no code for either | The recipe can be written once, with the module left open |
| **How should each be asked?** | `positions` needs one piece of text, so it was a web address: `/positions?account=A-1001`. `sum` needs a list, which had to be sent as a body | This can be worked out from the form of the request, so nobody has to write it |
| **Are the answers the same?** | Yes, for `positions`: four questions, asked 3,000 times each. Two were about accounts that don't exist. `sum` was only asked once, to see that it answered. Our own adapter, which lets our callers use a REST service, did the asking | A front and an adapter fit together, so the test can use what we have |
| **What does it cost in time?** | About 0.27 ms for each question, and 0.10 ms when asked directly, all on one computer | It is small, but it isn't nothing. A real network would add more |
| **What does it need?** | In a container, it used 84 MiB when it was allowed 128 or 256. Allowed only 48, it still answered 300 questions, with no room left | How much a program uses depends on how much it may have. So what it *needs* is a decision, and can't simply be measured |
| **Is `positions` a module?** | **Not yet.** It is a part of the pricing app, with no file of its own, and it has to be told where the accounts are kept | "Any Java module" is too wide. A module has to be something that can be picked up and used elsewhere (the first point under "Settled") |

## The steps

Each is a pull request of its own, and only the framework changes. The tests use the larder.

| | Step | Done when |
|---|---|---|
| 1 | **A recipe of parts in the catalogue.** It says what it needs, which ingredient is left open, what may fill it, and who owns it. Filling it gives another recipe, which needs what all its parts need together | The larder fills the gap. A Python program is refused, and so is a Java one that isn't a module, each with the reason. A filled recipe says how much memory it needs. **Done, 24 December 2026:** [spec 05](../specs/05-catalogue.md), section 51. |
| 2 | **The REST layer, and the test of it.** One program that puts REST in front of any module. A check asks the module and the front the same questions | The larder gives the same answers both ways, and so does a second module that needs a list. A front with a fault put into it on purpose is caught. **Done, 24 December 2026:** [the front's page](../../framework/front/README.md). |
| 3 | **From a no to a proposal.** A caller can say how far it will go, with the four words in spec 09: *single*, *running*, *known* or *new*. When nothing fits, the known recipes are looked through, and what would fit is tested and proposed | A caller that says nothing gets a no that says what is possible. One that says *new* gets a proposal, and two people have to approve it. One approval isn't enough, and the system can't give either. **Done, 24 December 2026:** [the page of the part that does it](../../framework/making/README.md) |
| 4 | **Made, found, and made again.** The approved recipe is started, and the Concierge sends the next caller to it. When the REST layer or the module has a new version, everything made from the old one is listed, and tested again | The waiter's next question is answered over REST. A fault is corrected in the REST layer, and the instance made from the old one is found, and replaced once the new one passes. **Done, 24 December 2026:** [the same page](../../framework/making/README.md#started-and-found), to the end |

`positions` comes after these, when the newcomer has finished, because it touches the first demo.

## Settled

With the user, 24 December 2026, all seven as suggested.

**1. Only a module can fill the gap.** "Any Java module" was too wide, as the trial showed.

> A module is a built file that says three things: what it answers, where to start, and which settings it must be given. The recipe asks for one of those, and refuses anything else. The larder would say "give me the path of the stock list". Whoever uses the recipe gives the settings, and a missing one is refused before anything is made.

Step 1 settled where a setting's value is kept: not in the catalogue. It differs from one computer to the next, and it may be private. The catalogue only says what each setting is for, and whoever starts the recipe gives the value.

So `positions` would first have to become a file of its own, as `pricing-calc-core` already is.

**2. How it is asked over REST is worked out,** and nobody writes it for each module.

> There is one rule. If the request is only pieces of text, it is a web address. Otherwise it is sent as a body. The rule belongs to the recipe's version, so a different rule is a new version.

It gives plain addresses, and nobody has to write or test any more code. It can't give a clever one, such as `/accounts/A-1001/positions`. A module's owner who wants that can write a front by hand, as the Java pricing service has today.

**3. A filled recipe has a name of its own,** and isn't the same address with the module added on the end.

> It is a new entry, such as `pkg:recipe/larder-over-rest@1.0`. It says which recipe it uses, and what fills it.

An address inside another address is hard to read. A name of its own also has somewhere to keep who approved it. The recipe with the gap is an ingredient of this one, as béchamel is of lasagne.

**4. What runs is two instances, one inside the other.** It is both the filled recipe and the larder program.

> The outer one is made from the filled recipe. The larder is a part of it, and is still an instance of `pkg:kitchen/larder@1.0?lang=java`.

This is how the pricing app records what runs inside it, so there is nothing new to learn. It also means that somebody who asks for the Java larder over REST is given the Java larder. The front changes how it is asked for, and not who does the work.

**5. The requestor approves amounts, and not money.** Spec 09 says the cost. But a cost in money needs a price for each place, and nothing has one.

> The amounts are memory, processors, and how long it takes to start. A price can be added when a place has one, with nothing else changing.

**6. The requestor starts it.** Whatever can start programs on a computer can usually do anything else there too. The Docker reader only looks, for that reason.

> There is a command for it, which starts only what was approved, and refuses anything else. In this plan it starts an ordinary Java program on the same computer. Docker can come later.

The system would never start anything by itself. If the caller says *known*, it is told that the recipe is ready, who can start it, and how long that takes.

Step 4 settled three things that follow from this:

- **A new version is a new proposal,** to the same two people. They approved what they were shown, and this is something else. So what is out of date is tested again by the system, and replaced by a person.
- **One is started for each approval.** A second would need as much room again, which nobody agreed to.
- **The settings are given each time.** They aren't kept, since some are private. So whoever replaces an instance gives them again.

**7. A program says whether it passed,** with questions that the module's owner chose. Whoever proposes a recipe can't be the one who passes it.

> The module's owner keeps a list of questions beside the module, including some that should be refused. An ordinary program asks them both ways, and every answer has to match. The result goes with the proposal, and the two people see it before they approve.

So the testing team here is a program, and the owner chose what it asks. If a module has no questions, it can't be used in a recipe yet.

Step 2 settled where they are kept: inside the module's build, beside the class that starts it. So a version and its questions can't come apart.

Step 3 added samples. What the larder answers depends on its stock list, so its owner keeps a small one there for the test. The settings of whoever asked are only needed when it is started.

## Things to watch

- **The REST layer opens a door.** The larder could only be asked from inside one program. Anybody who can reach the front can ask it, and we have nothing that checks who is calling. The proposal has to say that plainly to the module's owner.
- **REST says more about a refusal than we do.** Our replies give a reason in words. So "no such account" and "you left out the account" were both sent as the same kind of error (400), where somebody used to REST would expect two. Putting that right means changing what an error can say, for every module.
- **Only for a module that looks something up or works something out.** The test asks everything twice, and a web address may be asked again by programs on the way. A module that changes something, such as one that orders the fish, mustn't be used here. Nothing in the catalogue says which kind a module is, so its owner has to know.
- **The caller isn't told everything.** Inside our system, a reply can also say what was wrong with the data. Over REST that is lost. The test says what was left out, and the module's owner should see it.
- **Testing runs the module's code.** The program that makes the proposal starts the module to try it, before anybody has agreed. That is safe only because every module in the catalogue has an owner who put it there.
- **People are taken at their word.** The record says that Kim agreed for the larder's team, and nothing checks that it was Kim. This is so for every approval here, and it matters more when an approval opens a door.
- **It can only be reached from the same computer,** as built. The waiter's tablet would need it to be opened to a network, and that should wait until something checks who is calling.
- **How much memory to ask for.** The recipe's owner chooses the figure. What is really used can be compared with it later, through a platform's report. As built, Java is told to keep its own data within half of it, and nothing stops the whole program from going over.
- **The first caller waits.** Between the no and the answer there are a test, two people and a start. The system should say how far it has got, and not leave the caller to guess.

## Not in this plan

- **Any change to a demo.** `positions` waits for the newcomer to finish.
- **A module that isn't Java,** or a front that passes the question on to another program across the network.
- **A front that changes what is seen.** That is a lens, and has to follow the rules for lenses.
- **Starting things in Docker or Kubernetes.**
- **Parts inside parts inside parts.** One level is enough here.
- **Sharing an instance, handing it over and giving it up** (spec 09, section 9). That needs an instance that several teams use.
- **Asking for a part that nobody has built.** The agent demo has a way to do that, and joining the two can come later.
- **Money.**
