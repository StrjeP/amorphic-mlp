# Judging the answer: the agent demo

You have just taken charge of customer support at an online homeware shop. When a customer writes in, an AI answers in four steps: say what the message is about, take out the facts, find the rule that applies, and write the reply.

Some customers have been promised refunds they weren't owed. Nobody can say how many, or why. You want the answers put right, and you want each one to cost less. But two good replies are never worded the same, so you can't tell whether a change is better just by checking that nothing changed.

## Run it

You need Java 21, curl and jq. From the top of the repository:

```bash
./agent-demo tour
```

It takes about ten minutes, and a minute or two more the first time, while it builds. You approve each change with Enter, and four times you say which of two answers is right.

**No AI is called, and nothing is spent.** The shop and its customers are invented. The AI's answers are real, and were recorded beforehand.

To stop it and clear up:

```bash
./agent-demo down
```

## What you will see

1. **How bad it is.** The shop has 281 test tickets whose right answers are known. 197 are answered right, and 24 customers are promised something they aren't owed.
2. **A fix that isn't safe.** The system writes a better instruction for the step that goes wrong. It helps 19 customers and harms 3, so it is held.
3. **It learns from what it broke.** Its third try, together with a better instruction for writing the reply, is good enough for a trial.
4. **You are the judge.** New tickets arrive, and nobody has worked out their answers. Where the old and new versions differ, a person says which is right.
5. **Something is missing.** Nothing checks a reply before it is sent. The system works out what such a check would have to do.
6. **Built to order.** An AI delivers the check as code. The first version lets 9 wrong refunds through, so it is held. The second lets none through.
7. **A smaller, cheaper AI,** allowed only once names and card numbers are taken out, and somebody has signed for it.
8. **Ordinary code** takes over finding the rule, which is only counting days and adding up prices.
9. **One step does the work of two,** and every safeguard is still there.

## The moment that matters

This is step 2, from a real run:

```text
  Gained: 19 customers, wrong today and right with it. Lost: 3, right today and wrong with it
    (T-0205, T-0223, T-0645).
  The last of those wants £303 back. That is over £250, so a person must decide. Today one does.
    The new prompt promises the money.
```

A total would have hidden this: 16 more right answers looks like good news. So the system compares customer by customer. Where a mistake does real harm, nobody may be worse off, however many others gain. Elsewhere, a new version may lose no more customers than luck would explain.

A **prompt** is the written instruction an AI is given. By the end, after every change has been through the same checks:

![Right answers rise from 197 to 265 of 281, wrong promises fall from 24 to 2, and a ticket costs about half as much](../docs/articles/images/judging/ends.svg)

It isn't perfect. 16 tickets are still wrong, or vary from one run to the next, and each is known by name.

## Who decides

You do. The system finds what goes wrong, proposes a change, and shows who it would help and who it would harm. The part that checks and proposes is called the **governor**. A change that does too much harm is held, and you aren't asked to approve it. One that passes needs your yes twice: once to try it beside today's version, and once to release it. Some changes also belong to somebody else: finance approves the refund check, because the rules are theirs.

## Worth knowing

| Command | What it does |
|---|---|
| `./agent-demo tour` | The whole story |
| `./agent-demo run T-0219` | Answers one ticket, step by step, beside the right answer |
| `./agent-demo evals` | Marks all the test tickets, by kind |
| `./agent-demo decisions` | Every decision so far, with its evidence |
| `./agent-demo help` | Every command |

Look at the decisions before you run `down`, which clears the records.

## Where next

- **Why it works this way:** [the article](../docs/articles/judging-the-answer.md)
- **Do each step yourself:** [the guide](../docs/agent-guide.md), about 30 minutes
- **Every command and file, and how the answers were recorded:** [the demo in detail](DETAILS.md)
- **The next demo:** [Making room](../docs/articles/making-room.md), where the system sees a shortage coming
