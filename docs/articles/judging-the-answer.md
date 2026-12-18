# Judging the Answer: What the Agent Demo Shows

![Four demos, each building on the others](images/pipeline/series-judging.svg)

**TL;DR**

- **Two good replies are rarely the same text**, so when the steps are prompts on a language model, the decision is compared exactly and the wording is judged apart.
- **A better score can hide harm.** Each change is judged customer by customer: who was answered correctly before and would not be now?
- **Tests are not enough on their own.** A new prompt gained 22 customers and lost none in 275 tests, and on a live ticket it would then have promised a £645 refund that a person should decide.
- **A mistake becomes a test.** That ticket led to six new tests, and they now stop the same prompt before any customer is involved.

The first two demos ask a simple question of a new version: is its answer the same? [Moving the work](what-this-demo-shows.md) compares prices to the penny, and [Reshaping the pipeline](reshaping-the-pipeline.md) compares reports by their hash. This demo makes the same moves (try it, compare it, publish it or withdraw it) where that question no longer works.

It is still being built, and what follows is the first act. From the top of the repository, `./agent-demo evals` scores the pipeline and `./agent-demo candidates` judges the new prompts (Java 21, curl and jq). The shop and its customers are invented. The answers are real, recorded from an open model, so running the demo calls no model and costs nothing.

## You have just taken charge

Hearth & Hollow sells homeware online. When a customer writes in, four prompts run one after another:

| Step | What it does |
|---|---|
| **classify** | says what the ticket is about |
| **extract** | takes out the facts |
| **policy** | finds the clause of the returns policy that applies |
| **draft** | makes the decision and writes the reply |

Some customers have been promised refunds they were not owed. Nobody can say how many, or why, or whether the last change to a prompt helped.

You want three things: no customer given a wrong answer, shown by evidence; less to pay for each ticket; and changes that earn their place before they reach anyone.

## Finding out how bad it is

The shop has 281 test tickets whose right answers were worked out from the policy. The decision (refund, refuse, pass to a person and so on) and the clause it rests on can be compared exactly, so each ticket is right or wrong. They are scored by kind, so that a problem with one kind of customer cannot hide behind a good average.

![Today's pipeline: good on most kinds of ticket, poor on two](images/judging/scores.svg)

Of the 45 customers who asked too late, 11 were promised money or a replacement they were not owed.

## Finding out why

Every step's answer is recorded, so a wrong reply can be traced back to where it went wrong.

![One wrong reply, traced back to the step that caused it](images/judging/traced.svg)

All 27 wrong answers to late refunds pass through the same point: the policy step said that no clause applied. Its prompt never says what to do when a return comes too late, so the draft step was left without a rule, and it improvised. The customer sees the reply, but the prompt that needs attention is one step earlier.

## Lost and gained

A new policy prompt was written to fix this. Comparing two scores would not show whether it is safe, as a better total can hide harm to particular people. Both versions answer the same tickets instead, and the demo counts the customers whose answer changed:

- **gained:** wrong today, and right with the new version
- **lost:** right today, and wrong with the new version

![The new policy prompt on late refunds, customer by customer](images/judging/lost-and-gained.svg)

The smaller model shows why this matters. With today's prompts it scores better than the larger one on these same tickets, 22 right against 17, but it gains 10 customers and loses 5.

## How much harm is too much?

Language models are not perfectly steady, so one or two lost customers may mean very little. There are two rules, kept in the catalogue:

- **Where the harm is serious, none may be lost.** This covers refunds asked for too late, and tickets that a person must decide.
- **Elsewhere, the loss must be more than bad luck.** If the new version were no better or worse, each changed customer would be as likely to be lost as gained, like the toss of a coin. A version is held when luck alone would do that badly less than 1 time in 20. (Statisticians know this as McNemar's test.)

## Passed, and then stopped

On the first 275 tests the new policy prompt gained 22 customers and lost none. That earned it a trial, in which it answered 20 live tickets beside the published prompt while customers went on receiving today's answers.

![Passed every test, stopped by one customer, and now caught by the tests](images/judging/caught.svg)

Nobody knows the right answers to live tickets, so a person decides wherever the two versions differ. One customer was returning two armchairs, still wrapped, for £620 plus delivery. Anything over £250 is for a person to decide. Today's prompts refused, which was wrong. The new prompt would have promised the money, which is worse, as a promise is hard to take back. The new version was withdrawn.

The tests had missed it because they held too few ordinary, polite returns where the sum was the only problem. Six were added, and they now hold the same prompt on their own. Today's prompts get only 2 of the six right, which nobody knew either.

## A second fix, and the same lesson

The draft step had a fault of its own. Told correctly that a person should decide, it often decided anyway. One paragraph was added to its prompt to stop that, and on those tickets it went from 13 right to 42 out of 46.

![Two fixes: each good where it was aimed, each held for harm elsewhere](images/judging/two-fixes.svg)

It then lost 7 account customers. They had made simple requests, such as a change of surname, and the new prompt passed them to a person. It appears to have become too cautious, though that has not been tested.

Both prompts looked like clear improvements on the tickets they were written for. The harm was somewhere else each time, and only the other tickets could show it.

## What carries over, and what is new

| | The first two demos | Judging the answer |
|---|---|---|
| What is compared | Prices, or whole reports | The decision and its clause; the wording is judged apart |
| What counts as a match | The same answer | No customer worse off, beyond what luck explains |
| On live traffic | Both answers must agree | A person says which is right where they differ |
| After a mistake | The new version is fixed or withdrawn | The same, and the mistake becomes a test |

The governor plays the same part: it proposes from the evidence, a person approves, and each decision is recorded with what it rested on.

## What it does not show yet

- Neither new prompt is serving, so today's mistakes are still being made.
- The wording does not count yet. A second model reads the replies, and its verdicts are shown, but they cannot hold a version back. Some replies quote dollars, from a shop that sells in pounds, and still count as right.
- The tickets are invented, and there are only 20 live ones. Real customers will write things nobody thought of.
- The answers came from one model on two providers, Groq and Cerebras, which do not always agree. They matched on 9 of 10 partial refunds, and on about half of 10 late ones, where today's prompts are least steady.

## Where it leads

Better prompts make mistakes less likely, but they do not rule them out, and the shop's own rules could have caught every one of those refunds. In the next act the governor will propose that each refund is checked against the policy before it is sent. Where no such check exists, the system will ask for one to be built, and the new check will have to earn its place as any other change does.

The plan is [docs/agent-pipeline-demo-plan.md](../agent-pipeline-demo-plan.md), and the wider argument is in [The Governor: Letting Evidence Reshape a System](the-governor.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the demo's invented tickets. I find it a welcome way to accelerate things.
