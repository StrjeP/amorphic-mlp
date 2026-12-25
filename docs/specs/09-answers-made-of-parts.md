# Spec 09: Answers made of parts

**Status:** settled, 24 December 2026. Drafted by Claude from a discussion with the user, then settled with the user; the decisions are listed at the end. The user says that the idea will still grow. **One kind is built, from the first no to something that runs** (section 10): a part put in front of a module. No demo uses it yet.

**Sources:** the Composer and Uniform Access articles, and the notes on the catalogue. Follows on from [spec 07](07-the-concierge.md) (the Concierge). Builds on [spec 02](02-envelope-and-uniform-access.md) (how things are called), [spec 05](05-catalogue.md) (the catalogue) and [spec 08](08-lenses.md) (lenses). The example is a hotel.

---

## 1. Purpose

You ask a hotel for breakfast from its vegetarian kitchen, brought to your room. The kitchen only serves the dining room, and room service has never carried its food. Nobody offers what you asked for. But the kitchen can cook it, and room service can carry it, so the hotel could offer it by joining the two.

Programs meet the same problem. Somebody asks for a price over REST, a common way for programs to talk across a network, from the pricing module written in Java. If the module only runs inside another program, no single thing is all of that.

Today the Concierge says no, and gives the reason for each version. This spec is about the next step: working out which parts would make a yes, and proposing them.

## 2. Terms

These are in [the glossary](../terminology.md) too.

| Term | Meaning |
|---|---|
| **Part** | One of the things a recipe of parts brings together |
| **Recipe of parts** | How several parts are joined to make something that stays, such as a service ([spec 10](10-recipes-instances-and-resources.md)) |
| **Front** | A part that changes how something is asked for, such as a REST layer over a module |
| **Limit** | The most a caller will allow, such as a cost or a response time |
| **Accept** | How far the caller will let the system go to find an answer |
| **Instance** | One that exists: here, one running deployment of a recipe of parts |

**Constraint** and **preference** mean what they do in spec 07.

## 3. The request

**A request can say what each part must be.** "A REST service in Java" is unclear, because it doesn't say what has to be Java. This is clear:

| | The hotel | The program |
|---|---|---|
| **What is wanted** | Breakfast | A price |
| **Who does the work** | The vegetarian kitchen | The pricing module written in Java |
| **How it is asked for** | Brought to the room, by anybody | Over REST, written in anything |

So nobody has to say what the front is written in. It has to be able to use a Java module, and the planner can work out what that allows: Java, Kotlin, Scala or a Graal application.

**The caller also says what it will put up with.** The idea comes from the web, where a browser's *Accept* header says which kinds of answer it can take.

| | Examples | Can it bend? |
|---|---|---|
| **Constraints** | The Java module. No account numbers outside our network | Never, for any cost or speed |
| **Limits** | At most £5 a month. An answer within 200 ms | Not past the limit |
| **Preferences** | Cheaper before quicker. One that exists before a new one | Yes. They put the choices in order |

*Built, 25 December 2026: a caller can say the only place that will do, as a constraint.* Something that runs there is found. Nothing new is offered, because what is started runs on the computer where the command is used, and nothing says which place that is.

*Built, 25 December 2026: limits on memory, on processors, and on how long something may take to start.*

- **They are about what has to be made or started.** What runs already takes nothing more, so it isn't compared.
- **What is past a limit isn't tested or proposed.** The caller is told what it would take, and what they said they would allow.
- **The room counts only for whoever would own it,** since they pay for it. The wait counts for everybody.
- **What nobody has recorded isn't within a limit.** If nobody has said how long something takes to start, a caller with a limit on that is told so.
- **There is no limit yet on a price, or on how quickly something answers.** Nobody records either, so there is nothing to compare.

**Who is asking counts too.** What they are allowed to have, and to spend, adds constraints and limits of its own. The same request from two callers may get different answers.

## 4. The order of looking

Each step takes longer, and usually costs more, than the one before it:

1. **One thing that fits,** and is running. This is what the Concierge does today.
2. **Several parts joined,** already running, and that this caller may share.
3. **A recipe of parts that is known, but isn't running.** It was approved before, so it only has to be started.
4. **A new recipe of parts,** which has to be proposed, tested and approved.
5. **A part that nobody has built.** The system asks for it, and says exactly what it must do.

**Accept says how far down this list to go,** in one word:

| Accept | How far | For example |
|---|---|---|
| **single** | 1 | A caller that wants nothing in between |
| **running** | 2 | A caller in a hurry. This is what a caller that says nothing gets |
| **known** | 3 | One that can wait for an instance to start |
| **new** | 4 and 5 | One that is planning next year's work |

So nothing is ever started or built by surprise.

*Built, 24 December 2026, in [`making`](../../framework/making/README.md).* *single* gives no directions to something with a part in front, and says that there is one. *running* does. *known* says which approved recipe would do, who may start it, and what that takes. *new* covers the fourth step. Asking for a part that nobody has built, the fifth, isn't joined to it yet: the caller is told that nobody has written a recipe.

**A no opens a conversation.** When nothing fits as far as the caller will go, the answer doesn't stop at a refusal. It says what could be done by going further: the parts that would fit, or the one that is missing, what it would cost, and how long it may take. The caller can then say yes, change what it asked for, or leave it. Nothing is built until a person has agreed.

**The answer always says when it is made of parts,** what they are, and what the extra parts cost in time and money.

## 5. What a front can and can't change

Some wishes can be met by adding a part, and some can't:

| | Examples | Can a part be added for it? |
|---|---|---|
| **How it is asked for** | REST, a file format, an older form of the request | Yes: that is a front |
| **What does the work** | Which module, what it is written in | No. A Java front over the Python service is still priced by Python |

**A front is sometimes a lens.** If it changes only how you ask, it is an adapter. If it also changes what you see, it is a lens, and has to follow the rules for lenses. It can't be a way around them: a caller may have the whole only if it may have every part of it, or an approved lens stands in front of the parts it may not see.

## 6. Proposing, testing and approving

A new recipe isn't used at once. Two parts that work well may still be wrong together.

| Who | Does |
|---|---|
| **The Concierge** | Notices that nothing fits, and why |
| **The planner** | Finds parts that would fit together |
| **The governor** | Proposes the recipe, with its cost |
| **A testing team** | Checks that it works |
| **The requestor** | Approves the cost, and the running instance |
| **The module's owner** | Approves the new way of reaching it |

**Two people approve, for two reasons.** The requestor will own the instance and pay for it. The module's owner has to agree because a module that was only used inside one program would now be open to others.

**Whoever proposes a recipe can't be the one who passes it.** The testing team may be people or AI.

**The test is often easy.** A front must give the same answers as the module behind it. So the two are asked the same questions, as a new version is compared with an old one today.

*Built, 24 December 2026, in [`front`](../../framework/front/README.md).* The module's owner keeps the questions beside the module, in its build. At least one has to be a question that it answers, and at least one that it refuses. The front passes if every answer and every reason is the same, and if the module did what its owner said it would. Each question is asked twice, so the module mustn't change anything when it is asked, and its answers mustn't depend on the time. If the module has to be given settings, its owner keeps samples of those there too.

**How the approvals work,** built the same day:

- **Only what passed is proposed.** If it didn't, the caller is told what went wrong, and nobody is asked to agree.
- **The two have to be different people,** and the system can't be either of them. If the module's own team is asking, it has both reasons, and one person answers for it.
- **An approval is for what was shown:** the owner, the room, and the time to start. If one of those changes, everybody is asked again.
- **A team can take its answer back,** with a reason, until everybody has agreed. The proposal then waits for that team again. Once everybody has, the recipe is in the catalogue, and what was made from it can only be stopped.
- **One that is turned down isn't proposed again,** and whoever asks later is told who turned it down, and why. A new version of the module or of the recipe is a new proposal.
- **Each answers with a command,** which believes whoever says who they are (section 11).

**How one is started,** built the same day, in [`making`](../../framework/making/README.md):

- **A person starts it, with a command.** The system can't, because whatever can start programs on a computer can usually do anything else there too.
- **Only what was approved, only by the requestor, and one for each approval.** Writing a recipe in the catalogue by hand isn't approving it.
- **The inventory is told first.** If it can't be, nothing is started, since nobody would be sent there. It then follows the instance like any other (spec 07, section 5), and callers are sent there only once it has answered as itself.
- **It is an ordinary program on the same computer,** and can't be reached from another. It has the settings that it was given, and nothing else from whoever started it. What they were isn't recorded.
- **The record says** what was started, from which recipe, for whom, by whom, where, and why it was stopped.

Once it is approved, the recipe is in the catalogue, with an address of its own. Nobody has to work it out again, and the next caller may only have to be given directions. Each further instance needs approving only for its cost, and for what it may be sent.

**When a part changes version, the whole is tested again** with the new one. It moves only when it passes, as a patched service does in the forced change demo.

*Built, 24 December 2026.* What is running is compared with what the catalogue has now:

| There is | So |
|---|---|
| A newer version of the front's recipe | It is tested with the same module, and proposed as a new version of the filled recipe |
| A newer version of the module | The same, but only once callers are being sent to it. One on trial isn't put behind a front |
| A newer version of the front itself, which no recipe uses yet | It is listed, for the owner of the recipe. Nothing is tested |
| A part or a recipe that was withdrawn | No new caller is sent there. If something can take its place, that is proposed |

A command does this, `making propose`. It tries the new one as a program of its own, from the very files that would be started later, and stops it after the test. It can be run as often as anybody likes, or on a timer, because one that is waiting for an answer isn't tested or proposed twice.

**The same two people approve the replacement,** because they agreed to something else before. Then the requestor starts it. The old one is stopped only after the new one has answered as itself, and goes on if the new one doesn't start or doesn't pass.

## 7. Who owns what

Each part keeps the owner it has:

| | Owned by |
|---|---|
| **The module** | Its own person or team |
| **The front's recipe** (section 8) | Whoever wrote it |
| **The running instance** | The requestor, or their team. They pay for it too |
| **The recipe that joins them** | Looked after by the system |

So it is clear who is told when something is wrong. A wrong price goes to the pricing team. An instance that has stopped goes to the requestor. A fault in every REST layer goes to the owner of the front's recipe.

**The system looks after the recipe,** which means that it keeps it, watches it and proposes changes to it. It can't approve them.

## 8. The front has a recipe of its own

Nobody should write a REST layer each time one is needed. It is written once, as a recipe with one ingredient **left open**: any Java module. It can then be used with many modules ([spec 10](10-recipes-instances-and-resources.md), section 6).

If that recipe has a fault, it is corrected once, and every instance made from it is made again (section 6). [The forced change demo](../../demos/forced-change/README.md) shows this for a set of rules.

It isn't a **template**. The catalogue has those already, and each says, for one technology, how long to wait for something to start and what to do if it stops (spec 07).

## 9. Sharing an instance, and giving it up

**Sharing needs the owner's agreement.** A second team's calls add traffic, and may carry more private details than the instance was approved for. If the owner says no, the second team gets one of its own, from the same recipe.

**Whoever uses an instance is recorded** as an interested party. When the owner no longer needs it, others may:

- If somebody else still uses it, the system asks them to take it over, and to pay for it.
- If nobody will, its owner keeps it until a date, and everybody using it is told. An accepted risk works in the same way today.
- If nobody uses it, the system proposes taking the instance down. The recipe stays in the catalogue, so it can be started again.

**How it works.** Built 24 December 2026, by command:

- **A team asks to share it, and says what for.** One person from the owner's team agrees or says no, and it can't be the person who asked. The yes lasts until that team says that it doesn't need it any more, and a no until somebody else owns it.
- **Nobody is sent there without that yes.** The Concierge says whose it is instead.
- **Its owner can't stop it while others use it.** The owner gives it up first, and names a day. Each team that uses it is asked to take it over, and the first to agree owns it. That day can be put off, and not brought forward.
- **From that day its owner may stop it.** Nothing is stopped by the system. When nobody else uses it, it says that it can be stopped, and a person does that.
- **Whoever takes it over may also start it again,** and is asked about whatever would replace it. What takes its place is shared as it was.

**One of its own.** A team that was refused may have its own, if it accepts *new*. The same is true if nobody is running one that could be shared.

- **The recipe isn't approved again, or tested again.** What is approved is one more instance: for its cost, by somebody from the team that would own it, and for what it opens, by somebody from the module's team.
- **Each team may have one,** and starts, shares, gives up and replaces its own. A team that has one is sent there, and not to anybody else's.
- **A new version is approved for each team.** The first is asked first, because that is when the recipe is tested and written down. If that is turned down, no other team can have it either.

**The cost goes to whoever asked for it,** or took it over. Sharing that cost, or giving credit when others use it, is left for later. Recording who asked and who uses it, from the beginning, means that it can still be worked out.

## 10. What exists, and what is missing

| Needed | Today |
|---|---|
| Noticing that nothing fits, and why | Built: the Concierge |
| Joining steps to reach a result | Built: the planner. It knows what data each step needs and gives, but **not how a step is asked for** |
| Every way that a version can be called | Built: the catalogue can list them, and the Concierge gives them all ([spec 05](05-catalogue.md), section 49). **No demo's catalogue does yet.** The Java pricing service answers over REST too, and nothing says so |
| Saying what each part must be | Built, for two parts: the address says what does the work, and the request says how it will be asked ([spec 07](07-the-concierge.md), section 3) |
| Saying what could be put together | Built, for one part in front of a version that is running. If there is a recipe for it, it is tested and proposed |
| How far the caller will go (**accept**) | Built: the four words of section 4 |
| Limits | Built, for memory, processors and the time to start (section 3). **Missing:** a price, and how quickly something answers, because nobody records either. The planner can put the cheapest first, but can't be told a most |
| Something in front | Built, for REST: one front works for any module ([spec 02](02-envelope-and-uniform-access.md), section 7), and its answers can be compared with the module's own. It can be started, on the same computer |
| Asking for a part nobody has built | Built, in the agent demo: a **demand** |
| Comparing two answers to the same question | Built |
| Proposing, and approving by name | Built |
| A recipe for the front, with an ingredient left open | Built, for a front and a module: the catalogue checks what fills it ([spec 05](05-catalogue.md), section 51), and it can be approved and started |
| Finding what was made from an old version, and replacing it | Built (section 6) |
| Sharing an instance, handing it over and giving it up | Built, by command (section 9), and one of its own for a team that was refused |
| Knowing who uses an instance | Built, for what was made from a recipe of parts: its owner agreed to each team. For the rest, the Concierge records who it sent where |

**The ways a version can be called came first.** Without them, the system could build something that it doesn't need. A request that says what each part must be came second.

**What can be proposed is small on purpose.** When a version could do the work but can't be asked in the caller's way, the no names it, and the recipe that would put a front before it. The version has to be running, the caller has to be allowed to have both it and the recipe, and it can't be withdrawn or on trial. No price is given, only how much room it takes and how long it may take to start.

[The plan](../history/parts-plan.md) is finished, for a kitchen. The next step is a real module: `positions`, with a REST layer in front. It waits until a newcomer has finished with the first demo.

## 11. Decided

*The words here are the ones used when each was decided. Since then, a **combination** is called a recipe of parts, a **copy** is an instance, and the front's **template** is a recipe with an ingredient left open.*

24 December 2026, by the user:

- **The caller says whether it will accept a part being added,** as a browser says what it accepts. Budget, performance and security count too, and so does who is asking.
- **A combination is proposed.** A testing team may check it.
- **One that was proposed before is in the catalogue,** and may lead to a running copy that can be shared.
- **Who does what** is as in section 6, and a missing part is asked for.
- **What is kept is a recipe.** A plan and a recipe are the same thing here.
- **Each part has its own owner.** The module has a person or team, the template has one too, and the running copy belongs to the requestor or their team. The system looks after how they are joined, and the requestor is an interested party.
- **The cost goes to the caller.** Sharing it waits.
- **"In Java" is about the module that does the work.** What is in front of it can be written in anything that can use it.
- **A front is sometimes a lens.**

From the draft's open questions, the same day, all as suggested:

- **Accept is one of four words:** *single*, *running*, *known* or *new*. A caller that says nothing gets *running*.
- **A no isn't only a refusal.** The user: it may be the start of a conversation about building it for them, or not.
- **Asking for a missing part comes with *new*,** and needs no word of its own.
- **Two approve a combination:** the requestor, and the module's owner.
- **The recipe is approved once,** and each copy for its cost and for what it may be sent.
- **A combination is tested again when a part changes version.**
- **A copy that nobody will take over is kept until a date** by its owner, who owns it and pays the bills until then.
- **If anything is built, it starts with recording every way that a version can be called.** After that, one combination: `positions`, which lists what an account holds and runs only inside the pricing app, with a REST layer in front.

The same evening, by the user:

- **Everybody is trusted in this version.** Callers and approvers are who they say they are, and nothing checks. The record says who agreed, and for whom, so that people can see how a decision was reached. It isn't proof of who they were. **The full version will need people and programs to identify themselves.**

**Left for later:** sharing the cost or giving credit for reuse, combinations of more than two or three parts, and signed directions.
