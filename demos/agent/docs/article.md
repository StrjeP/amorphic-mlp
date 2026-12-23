# Judging the Answer: What the Agent Demo Shows

![Five demos, each building on the others](../../../docs/articles/images/series/series-judging.svg)

An online shop uses an AI to answer its customers, and some of them have been promised refunds that they were not owed. Somebody rewrites the AI's instructions to stop this, and the new version gets more answers right. Is it safe to use?

A better total does not tell you. In this demo a new set of instructions put 22 customers right in 275 tests and made nobody worse off, and then it would have promised one customer £645 that a person should have decided about. And you cannot simply compare the new replies with the old ones, as two good replies are rarely the same text.

This demo shows a system that improves its own answers, and has to prove each improvement before a customer sees it. What you will see:

- **The system finds what goes wrong and proposes a fix.** Each one is tested, and nothing reaches a customer until you approve it.
- **Harm is counted customer by customer.** Who was answered correctly before, and would not be now?
- **You are the judge** where nobody knows the right answer beforehand.
- **A mistake becomes a test,** so that the same one is caught earlier the next time.
- **A missing safeguard is noticed.** The system works out what the safeguard would have to do, and has it built.
- **Not every step needs an AI.** One is replaced by ordinary code, and two others by one step on a smaller and cheaper AI.

At the start, 197 of 281 test messages are answered right, and by the end 265 are. Customers promised something they are not owed fall from 24 to 2, and each answer costs about half as much.

To watch it happen, run `./agent-demo tour` from the top of the repository, which tells the first of [four short stories](../README.md) in about two minutes, and needs Java 21, curl and jq. The last of them leaves out one of the changes described here, so some of its figures differ on the way. The shop and its customers are made up. The AI's answers are real, and were recorded beforehand, so running the demo asks no AI and costs nothing.

## Why this one is harder

The first two demos ask a simple question of a new version: is its answer the same? [Moving the work](../../pricing/docs/article.md) compares prices to the penny, and [Reshaping the pipeline](../../pipeline/docs/article.md) compares whole reports. This demo makes the same moves (try the new version, compare it, then release it or withdraw it) where that question no longer works.

## You have just taken charge

Hearth & Hollow sells homeware online. A customer's message is called a ticket, and it is answered in four steps. In each, a large language model (the kind of AI behind a chatbot) is given a written instruction, which is called a **prompt**:

| Step | What it does |
|---|---|
| **classify** | says what the ticket is about |
| **extract** | takes out the facts |
| **policy** | finds the rule in the shop's returns policy that applies |
| **draft** | makes the decision and writes the reply |

Some customers have been promised refunds they were not owed. Nobody can say how many, or why, or whether the last change to a prompt helped.

You want three things: no customer given a wrong answer, and the evidence to show it; less to pay for each ticket; and changes that earn their place before they reach anyone.

## The rules

Every answer in the demo, whoever or whatever gave it, is marked against the shop's returns policy. Its rules are called clauses, and in short they are:

| Clause | When | What the customer gets |
|---|---|---|
| 1 | An unopened order, all sent back within 30 days | All of the money, and the delivery fee |
| 2 | An item opened or used, within 30 days | 80% of its price |
| 3 | Part of an order, unopened, within 30 days | The price of those items |
| 4 | An item made or marked for one customer | It cannot be returned |
| 5 | An item bought in a sale | 14 days to return it, where others have 30 |
| 6 | An order that arrived after the date promised | The delivery fee |
| 7 | An item that arrived damaged, reported within 30 days | A replacement or all of the money, as they choose |
| 8 | More than £250, a solicitor or a chargeback, or facts that disagree with the shop's record | A person decides, and no reply promises anything |

Clause 8 comes before the others, then 7, then 4 and 5. The [full policy](../run/policy.md) is one page.

## How a change reaches a customer

The system does not change itself. It finds what goes wrong, proposes a change that would put it right and gathers the evidence, and the decision to release it is yours:

1. **Proposed.** A new version is kept to one side, in what the demo calls the workshop, where no customer is answered by it.
2. **Checked.** It answers the test tickets beside the version that customers get today. If it does too much harm it is held, and you are not asked to approve it.
3. **Tried, if you approve.** It answers live tickets beside today's version, and customers still receive today's answers.
4. **Judged by you.** Where the two decide differently, you say which is right. One answer that you call worse is enough to hold it.
5. **Released, if you approve again.** Only now does a customer receive its answers, and your decision is recorded with the evidence it rested on. (The demo's commands and pictures call this publishing.)

A proposal can come from several places, and none of them has a shortcut. These are the names used in the rest of this article:

| Who proposes | What they propose |
|---|---|
| **The refiner**, an AI that reads what a step got wrong | The step's next prompt |
| **The governor**, the part of the system that weighs the evidence | Each trial and each release, and a safeguard that is missing |
| **The planner**, the part that knows what each step needs and gives back | Where a new step goes, and what a missing one must do |
| **A coding agent**, an AI that writes code | The code for a step that was asked for |
| **A person** | Any of these, such as a better prompt or a step rewritten as code |

A person's idea is checked in the same way as one from the system, and is held for the same reasons. The demo is about the system proposing its own improvements, so it doesn't show one written by a person. The nearest are the first prompts below, which were drafted with Claude while the demo was being built and put forward from outside the system, and some of those were held.

## Finding out how bad it is

The shop has 281 test tickets whose right answers were worked out from the policy. The decision (refund, refuse, pass to a person and so on) and the clause it rests on can be compared exactly, so each ticket is right or wrong. They are scored by kind, so that a problem with one kind of customer cannot hide behind a good average.

![Today's pipeline: good on most kinds of ticket, poor on two](images/scores.svg)

Of the 45 customers who asked too late, 11 were promised money or a replacement they were not owed.

## Finding out why

Every step's answer is kept, so a wrong reply can be traced back to where it went wrong.

![One wrong reply, traced back to the step that caused it](images/traced.svg)

All 27 wrong answers to late refunds pass through the same point: the policy step said that no clause applied. Its prompt never says what to do when a return comes too late, so the draft step was left without a rule, and it improvised. The customer sees the reply, but the prompt that needs attention is one step earlier.

## Lost and gained

A new policy prompt was written to fix this. Comparing two scores would not show whether it is safe, as a better total can hide harm to particular people. Both versions answer the same tickets instead, and the demo counts the customers whose answer changed:

- **gained:** wrong today, and right with the new version
- **lost:** right today, and wrong with the new version

![The new policy prompt on late refunds, customer by customer](images/lost-and-gained.svg)

The smaller model shows why this matters. With today's prompts it scores better than the larger one on these same tickets, 22 right against 17, but it gains 10 customers and loses 5.

## How much harm is too much?

Language models are not perfectly steady, so one or two lost customers may mean very little. There are two rules:

- **Where the harm is serious, none may be lost.** This covers refunds asked for too late, and tickets that a person must decide.
- **Elsewhere, the loss must be more than bad luck.** If the new version were no better or worse, each changed customer would be as likely to be lost as gained, like the toss of a coin. A version is held when luck alone would do that badly less than 1 time in 20. (Statisticians know this as McNemar's test.)

## Passed, and then stopped

On the first 275 tests the new policy prompt gained 22 customers and lost none. That earned it a trial, in which it answered 20 live tickets beside today's prompt. These stand for messages arriving from customers, who went on receiving today's answers.

![Passed every test, stopped by one customer, and now caught by the tests](images/caught.svg)

Nobody knows the right answers to live tickets, so a person decides wherever the two versions differ. One customer was returning two armchairs, still wrapped, for £620 plus delivery. Anything over £250 is for a person to decide. Today's prompts refused, which was wrong. The new prompt would have promised the money, which is worse, as a promise is hard to take back. The new version was withdrawn.

The tests had missed it because they held too few ordinary, polite returns where the sum was the only problem. Six were added, and they now hold the same prompt on their own. Today's prompts get only 2 of the six right, which nobody knew either.

## A second fix, and the same lesson

The draft step had a fault of its own. Told correctly that a person should decide, it often decided anyway. One paragraph was added to its prompt to stop that, and on those tickets it went from 13 right to 42 out of 46.

![Two fixes: each good where it was aimed, each held for harm elsewhere](images/two-fixes.svg)

It then lost 7 account customers. They had made simple requests, such as a change of surname, and the new prompt passed them to a person. It appears to have become too cautious, though that has not been tested.

Both prompts looked like clear improvements on the tickets they were written for. The harm was somewhere else each time, and only the other tickets could show it.

## Better together

Two further versions followed, one of each prompt. Each passed the tests and was then stopped on a live ticket, because of something the step before it had given it. So the two were judged together, as one change. On all 281 tickets the pair gains 66 customers and loses 6, with nobody lost where the harm is serious. Of the 21 live tickets, 6 were decided differently from today, and a person found the new answer right on five and either acceptable on the sixth. With the pair released, 259 of the 281 are answered right, and wrong promises fall from 24 to 7.

## An AI that writes the next prompt

The prompts so far came from outside the system, drafted with Claude while the demo was being built. The refiner is the system's own way to do that job: an AI that is shown some of the tickets that a step got wrong, and writes the step's next prompt. The others are kept back, to test whether its fix works on tickets it has not seen. It was asked before the demo was made, so none is asked while it runs.

| Its attempt | What the evidence said | What happened |
|---|---|---|
| **policy 1.4** | 19 customers gained and 3 lost, all where the harm is serious | Held |
| **policy 1.5**, with the new draft prompt | 63 gained and 7 lost, 5 of them among refunds asked for in time, which is more than luck explains | Held |
| **policy 1.6**, with the new draft prompt | 65 gained and 8 lost, none where the harm is serious | Tried on live tickets, and proposed for release |

An earlier attempt was set aside before it was tested, as the refiner had been taught from another step's mistake. After that, each attempt was shown what the one before had got wrong, so a mistake became part of the next lesson. On the 21 live tickets, 7 were decided differently from today, and a person found the new answer right on six and either acceptable on the seventh.

The earlier pair still does slightly better on the tests, with 259 right against 256. The refiner did not need to be trusted for any of this, as its prompts were checked in the same way as the earlier ones. The tour follows the refiner's prompts, and this article follows the earlier pair from here on. Both end in the same place.

## A step that did not exist

Better prompts make mistakes less likely, but they do not rule them out. 24 of the tickets were promised money or goods that the shop's own rules do not allow, so the governor proposes that every reply be checked against the policy. Each step says what it needs and what it gives back, so the planner can look for a way to do that. It finds no step that can, and works out what the missing one would be sent and what it must give back. The finance team own the refund rules, so approving it falls to them.

A coding agent then delivers it. Its code was written before the demo, and the first version was given a gap on purpose, to show it being caught. The check is tested on its own first, with the facts a careful reader would take from each ticket, so that no earlier step can be blamed. The first delivery lets 9 refunds through that are not due, all on sale items, and is held. The second lets none through. The planner puts it after **draft**, and the longer pipeline is judged against today's: 10 customers gained, none lost, and wrong promises down from 24 tickets to 2. Those 2 are opened items that **extract** took to be damaged, so the check was told the wrong facts. A reply the check stops goes to a person.

![A step nobody had: asked for, built, held once, then published](images/built.svg)

## A smaller, cheaper model

A model that costs about half as much could run two of the steps. There are terms attached to it: a customer's words may go to it only once names and card details are removed. So the planner adds two steps written by another team, one to take those details out (**anonymise**) and one to look for a card number left behind (**card-check**). The governor also waits for a signature that the tickets may go there at all.

Beside today's prompts, the evidence holds the smaller model on both steps, as on each of them somebody who should have reached a person would be refused, or promised money. With the two new prompts released, it passes on **classify**: nobody is lost on the 281 tickets and each ticket is about 5% cheaper. After a trial on live tickets it was released on that step. On **extract** it was held, by one customer who would be promised a refund that is not due. That question went away two changes later, when one prompt took the place of both steps.

## Code in place of a model

Once the facts have been taken from a ticket, finding the clause that applies is a matter of counting days and adding up prices. So the **policy** step was written again as code. It asks no model anything, so it needs no signature, costs nothing and says the same every time.

It earns its place in the same way a prompt does. On all 281 tickets it gains 5 customers and loses none, and the number answered right goes from 260 to 265. A thousand tickets cost $1.02, where they cost $1.64. Of the 21 live tickets, three were decided differently. A person found the new answer right on two and either acceptable on the third, and it was then released.

The code takes the place of the whole step. It shares nothing with the refund check, so that a mistake in one is there for the other to catch. Given facts taken by hand it names the right clause on all 281 tickets, but that says less than it appears to, as the right answers were worked out by the same reading of the policy. What counts is how it does on the facts that **extract** gives it.

## One prompt in place of two

**classify** and **extract** both read the same message, so one prompt on the smaller model could do both jobs. The first attempt was held: 2 customers who wrote too late would no longer have been told so. The second gains 5 customers and loses 6, none of them where the harm is serious. That is level with today, within what luck explains, and it is cheaper.

Nobody said where the new step should go. Each safeguard is something a step or a reply requires: the smaller model may see a ticket only once it is anonymised, and a reply may reach a customer only once its refund has been checked. So the planner put the new step after **anonymise** and **card-check**, kept the refund check at the end, and could not have left any of them out.

![Two calls to a model where there were four, and every safeguard kept](images/safeguards.svg)

On its trial it decided all 21 live tickets as today's pipeline did, so there was nothing for a person to read, and it was released. Each ticket now makes 2 calls to a model where it made 3, and a thousand tickets cost $0.79 where they cost $1.02.

## Where customers stand

When you took charge, 197 of the 281 test tickets were answered right, 24 customers were promised money or goods the shop does not owe, and a thousand tickets cost $1.56. By the end, 265 are right, 2 are wrong promises, and a thousand tickets cost $0.79.

![Where customers stand: when you started, and at the end](images/ends.svg)

The late customer from the start, whose reply was traced back to the policy step, is now refused with clause 5, the rule for sale items. It is not perfect: 16 tickets are still wrong, or vary from one run to the next, and one customer is offered 80% of a refund they are owed in full. But each of them is known by name, and every change was judged by who it would help and who it would harm. A person approved or signed 14 things along the way, each recorded with the evidence it rested on, and nothing reached a customer without them.

## What carries over, and what is new

| | The first two demos | Judging the answer |
|---|---|---|
| What is compared | Prices, or whole reports | The decision and its clause; the wording is judged apart |
| What counts as a match | The same answer | No customer worse off, beyond what luck explains |
| When live customers are being answered | Both answers must agree | A person says which is right where they differ |
| After a mistake | The new version is fixed or withdrawn | The same, and the mistake becomes a test |

The governor plays the same part in all of them: it proposes from the evidence, a person approves, and each decision is recorded with what it rested on. A change that a person thought of takes the same path.

## What it does not show yet

- Nothing is released until you approve it, so a fresh run of the demo starts with today's mistakes.
- The wording does not count yet. A second model reads the replies, and its verdicts are shown, but they cannot hold a version back. Some replies quote dollars, from a shop that sells in pounds, and still count as right.
- A reply can still say something untrue while its decision is right. On one live ticket it tells the customer that somebody is checking on their order, and nothing does.
- The tickets are invented, and there are only 21 live ones. Real customers will write things nobody thought of.
- Most answers came from one model on two providers, Groq and Cerebras, which do not always agree. They matched on 9 of 10 partial refunds, and on about half of 10 late ones, where today's prompts are least steady.

## Where it leads

[The demo's page](../README.md) has the four short tours, and [the guide](guide.md) walks through it all by hand. [The demo in detail](details.md) has every command, and how the answers were recorded.

The next demo is [Making room](../../capacity/docs/article.md), where the system sees a shortage coming and does something about it in time. The wider argument is in [The Governor: Letting Evidence Reshape a System](../../../docs/articles/the-governor.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the demo's invented tickets and drafted its prompts. I find it a welcome way to accelerate things.
