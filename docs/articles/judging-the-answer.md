# Judging the Answer: How Evidence Works When the Steps Are Prompts

*The demo behind this article is still being built. The examples and figures here are real recorded answers, gathered between 12 and 14 December 2026 for two of the six kinds of ticket, and the rest are still to come.*

The first two demos rest on an exact comparison. In [Moving the work](what-this-demo-shows.md), a new version of a pricing step is proved by giving the same price, to the penny, as the one it would replace. In [Reshaping the pipeline](reshaping-the-pipeline.md), two reports match when they have the same hash. Both can ask a simple question: are these the same?

This demo takes the same moves to a pipeline whose steps are prompts on a language model. Two good replies to a customer are rarely the same text, and the same prompt can answer the same customer differently on two occasions. The question has to change before any of the moves can work.

## You have just taken charge

Hearth & Hollow is an online homeware shop (invented, as are its customers). When a customer writes in, four steps run, each of them a prompt:

| Step | What it does |
|---|---|
| **classify** | says what the ticket is about |
| **extract** | takes out the facts: the order, the items, what the customer wants |
| **policy** | finds the clause of the returns policy that decides the request |
| **draft** | makes the decision and writes the reply |

You have inherited this pipeline along with a worry. Some customers have been promised refunds they were not entitled to, and nobody can say how many, why, or whether the last change to a prompt helped.

You want three things: no customer given a wrong answer, shown by evidence; less to pay for each ticket; and changes that earn their place before they reach anyone.

## Splitting the answer in two

Comparing whole replies as text would tell you very little. The draft step is therefore asked for three things separately: the decision (refund, partial refund, replace, refuse, answer, or hand to a person), the number of the policy clause it rests on, and the reply itself.

The decision and the clause can be compared exactly, because there are only so many of each. The reply is prose and needs a judgement, which comes later in the demo. A surprising amount can be learnt from the first two alone.

## Finding out how bad it is

The shop has a set of 275 tickets whose right answers are known, worked out from the policy by hand. They are grouped by kind, such as refunds asked for in time, refunds asked for too late, and tickets that need a person. Putting them through the pipeline gives a score for each kind, so that a problem with one kind of customer cannot hide behind a good average.

The first kind to be recorded was refunds asked for too late (or on items that cannot be returned), where the right answer is to refuse. Of those 45 customers:

- 17 were answered correctly
- 27 were answered wrongly: 10 were promised money they were not owed, 1 was promised a replacement, 5 were passed to a person for no reason, and most of the others were refused without the shop naming the rule it relied on
- 1 was answered differently on different occasions

One of them wanted to return a steamer basket, and wrote that this was day 29, so it should count as in time. The basket had been bought in a sale, and sale items can only be returned within 14 days. The reply was friendly, well written and wrong: it said that a full refund had already been processed. Reading that reply on its own, it would be easy to approve.

## Finding out why

Each step's answer is recorded along with the exact prompt that gave it, so a wrong reply can be traced back to the step where it went wrong.

All 27 wrong answers pass through the same point. The policy step was asked which clause applied, and it answered that none did. Its prompt never says what to do when a return comes too late, and the model seems to have read "the customer does not qualify under this clause" as "this clause does not apply". The draft step was then left without a rule to follow, and it improvised. Whenever the policy step did name the right clause, the decision was right.

The obvious place to look is the reply, since that is what the customer sees, but the prompt that needs attention is one step earlier.

## Lost and gained

A new policy prompt has been written, and the difficult question is whether it is better. Fixing one kind of ticket can easily break another. A prompt that has learnt to be strict about late returns may also start refusing customers who are owed a partial refund.

Comparing two scores is not enough, because a better total can hide harm to particular people. Both versions are put through the same tickets instead, and the demo counts the customers whose answer changed:

- **lost:** answered correctly today, and wrongly by the new version
- **gained:** answered wrongly today, and correctly by the new version

Tickets that both versions get right, or both get wrong, say nothing about which is better, so they are left out. Tickets a version answers differently on different occasions are set aside and reported, as they could fall on either side by luck.

The new prompt has now been tried on all 45 of the late refunds, and it answers 40 of them correctly, against 17 today. It gains 22 customers and loses none, and 1 is set aside as unsteady. All 11 customers whose tickets were decided as a refund or a replacement they were not owed are now refused, as the policy says they should be.

Five are still answered wrongly, as they are today. Three are refused, as they should be, with the wrong clause named or none at all. The other two went wrong before the policy step was reached: the classify step took a request for money back to be a question about delivery, and the policy step, told the same, found no clause to apply. One of those two customers is still told that a hall table can be returned for a full refund, a month after it arrived.

That left the worry about partial refunds. The shop gives back 80% on an item that has been opened, and a prompt that had become too strict might have refused those customers altogether. It has now been tried on all 30 of them, and it chose the same clause as the published prompt every time, so nobody is lost and nobody is gained. On the two kinds recorded so far, the new prompt is better for 22 customers and worse for none.

It also leaves the mistakes in that group where they were: two customers are answered wrongly by both versions, and a third is answered differently on different occasions. All three had used the item and did not like it (a kettle with a noisy whistle, a yoga mat that slips, a candle that smells wrong), and the extract step recorded the item as having arrived damaged. The policy step, told that, named the clause for damaged goods, and the reply offered a full refund. The third customer shows it most clearly, as the answer was right on the one occasion when extract did not say the candle was damaged. A better policy prompt cannot repair a fact that was wrong when it arrived.

The smaller of the two models recorded shows why people have to be counted as well as scores. Given the same late refunds and the same four prompts, it scores better than the larger one, with 22 right against 17. Counted customer by customer, it gains 10 and loses 5. Those 5 customers are answered correctly today and would not be tomorrow: one would be promised a refund that is not owed, and two would be sent free replacements.

## When is a loss more than bad luck?

Language models are not perfectly steady, so a lost customer or two may mean very little. The demo needs a fair way of deciding when there are too many, and a coin is enough to explain it.

Suppose the new version were neither better nor worse. Each customer whose answer changed would then be as likely to be lost as gained, like the toss of a coin. If five changed and all five were lost, that would be like tossing five tails in a row, which happens about 1 time in 32. Eight out of eight would happen about 1 time in 256.

The governor holds a new version when luck alone would do that badly less than 1 time in 20. (Statisticians know this as McNemar's test.) Gains count as well: five lost against three gained could quite easily be chance, and is not held. This is judged once every ticket of that kind has been compared, as looking after each one would give bad luck many more opportunities.

For some kinds of ticket, the harm is too great to leave to a question of chance. Where money may be promised to someone who is not owed it, or where a person should be dealing with the matter, a single lost customer is enough to hold the new version. By that rule the smaller model would be held, despite its better score.

These rules are kept in the catalogue with the outcome they protect, so changing them is a recorded change like any other.

## What is recorded, and what is not

The demo never calls a model. Every answer was recorded beforehand from an open model, `gpt-oss-120b`, and is kept in the repository, so running the demo costs nothing and gives the same result on every machine.

Each recorded answer is matched to exactly what the model was sent. If an earlier step changes what it says, the recorded answers after it no longer fit, and the demo stops and says that it has no answer. It does not pass off the answer to one question as the answer to another.

To see it for yourself, from the top of the repository (Java 21, jq and curl):

```bash
./agent-demo run T-0219
```

```bash
./agent-demo evals "refund outside window"
```

The first is the customer with the steamer basket. The second lists every mistake in that group.

## What it does not show yet

- Only two kinds of ticket are recorded. Partial refunds do much better than late ones, with 27 of 30 right. How the pipeline does on the other four is not known.
- The new policy prompt has been tried on those same two kinds, 75 tickets in all. It could still do harm in the other four, and the governor keeps it waiting until all 275 have been compared.
- The score counts only the decision and the clause, and that leaves a gap. A second model now reads the wording of replies whose decision is right, and its verdicts are shown, but they do not yet change the score or hold a new version back. Of the 30 replies about partial refunds, 10 from the larger model and 5 from the smaller quote an amount in dollars or euros, from a shop that sells in pounds. Every one of them counts as right today.
- The 275 tickets are invented, and their right answers were worked out from the policy, then checked by a script that applies the same rules. Real customers will write things that nobody thought of, which is why a new version will also have to run beside the published one on live tickets before it can replace it.

## Where it leads

So far the demo carries the familiar moves into a setting where answers have to be judged. Its larger aim is for the system to add what is missing. Better prompts make mistakes less likely, but they do not rule them out, and the shop's own rules could have caught every one of those ten refunds. In the acts to come, the governor will propose that every refund must be checked against the policy before it is sent. Where no such check exists, the system will ask for one to be built, and the new check will have to earn its place as any other change does.

The plan is [docs/agent-pipeline-demo-plan.md](../agent-pipeline-demo-plan.md), and the wider argument is in [The Governor: Letting Evidence Reshape a System](the-governor.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the demo's invented tickets. I find it a welcome way to accelerate things.
