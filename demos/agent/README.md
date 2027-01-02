# Agent demo: judging the answer

Shows how an agentic AI workflow can be improved safely, when no two good answers are worded the same. Leads to the system asking for a guardrail that nobody had built, and to better answers at about half the cost.

The example is an online shop that uses an AI to answer its customers' messages. Some have been promised refunds they weren't owed.

**If you start here,** two ideas help:

- **A new version runs beside the old one** first, and a person approves it. [The pricing demo](../pricing/README.md#1-moving-the-work) shows this with prices, which are easy to compare.
- **Each step says what it needs and what it guarantees,** so the system can see when one is missing. Here is [an example with three steps](../pipeline/docs/deep-dive.md#finding-a-step-that-adds-nothing).

The shop is invented. The AI's answers are real, but were recorded beforehand, so running it costs nothing.

The four stories are best read in order, but each tour runs by itself.

## 1. A fix that isn't safe

*Sixteen more right answers can still be bad news.*

The AI answers in four steps, and each follows a written instruction, called a **prompt**. The shop has 281 test messages whose right answers are known. The AI gets 197 right. In 24, it promises something the shop doesn't owe.

The system finds the step that causes most of it, and an AI writes a better prompt. That helps 19 customers and harms 3, and one of those would be promised £303 that a person should decide on. So the fix is held, and you aren't even asked. The third try is safe enough to put to you.

```bash
./agent-demo tour
```

You need Java 21, curl and jq. The tour takes about two minutes, and a minute or two more the first time, while it builds. When you have finished, `./agent-demo down` clears up.

## 2. You are the judge

*Nobody has worked out the right answers to new messages, so a person has to decide.*

21 new messages arrive. Today's version and the new one both answer them, and customers still get today's answers. The two decide 14 the same, so only seven need reading.

You read one and say which answer is right. If you say the old one, the trial ends there, however good the tests were. If none is worse, you can release the new version.

```bash
./agent-demo tour judge
```

## 3. Something is missing

*The system can ask for a safeguard that nobody has built.*

Better prompts make mistakes rarer, but they don't rule them out. 8 test messages still promise too much, and nothing checks a reply before it is sent.

No step can do that. So the system works out what the missing one must do, and has it built. The first version lets 9 wrong refunds through, and is held. The second lets none through. Wrong promises fall from 8 to 2.

```bash
./agent-demo tour missing
```

## 4. The same answers for less

*A saving is tested like any other change, and can't remove a safeguard.*

Ordinary code takes the place of one step. A smaller AI could do the work of two more, but only once names and card numbers are taken out, and somebody has signed.

The system finds two steps that another team wrote to do that. One of them catches a card number that the other missed. Every safeguard stays, and the cost falls by more than half.

```bash
./agent-demo tour less
```

Stories 2 to 4 take about two minutes each.

## Where it ends up

![Right answers rise from 197 to 265 of 281, wrong promises fall from 24 to 2, and a ticket costs about half as much](docs/images/ends.svg)

It isn't perfect. 16 messages are still answered wrongly, or differently from one run to the next, and each is known by name. `./agent-demo decisions` shows everything you approved, with its evidence. Look before you run `down`, which clears it.

## Go further

- [The stories in full](docs/stories.md)
- [The deep dive](docs/deep-dive.md): why each step works
- **The larger ideas:** [the article](docs/article.md)
- **Do each step yourself:** [the guide](docs/guide.md), about 30 minutes
- [The details](docs/details.md): every command and file, and how the answers were recorded
- [The next demo](../capacity/README.md): the system sees a shortage coming, and makes room in time
