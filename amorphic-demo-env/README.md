# Moving the work: the pricing demo

You have just taken charge of an app that quotes prices to customers. The app is written in Java, but its prices come from a separate Python service. You would like one Java app: less to run, and fewer calls between programs.

Rewriting the pricing in Java is the easy part. The hard part is switching to it without giving any customer a wrong price. This demo shows how to do that in small steps, each one checked before the next.

## Run it

You need Docker, curl and jq. From the top of the repository:

```bash
./pricing-demo tour
```

It takes about ten minutes, and a few more the first time, while Docker builds. The tour explains each step as it goes, and nothing changes until you press Enter to approve it. A steady stream of customer quotes runs throughout, and every answer is checked.

To stop it and clear up:

```bash
./pricing-demo down
```

## What you will see

**Act 1: from Python to Java**

1. **Python answers everyone.** This is the starting point.
2. **Java is compared, and caught.** Every request also goes to the new Java version, but customers still get Python's answer. Java gets some prices wrong.
3. **Java is fixed, and compared again.** This time every answer matches.
4. **Java answers a few customers, then half, then all.** Python is still asked, to check each answer.
5. **Python is switched off.**

**Act 2: into the app**

6. **The same steps again.** The Java pricing now runs inside the app. It is compared with the separate Java service, answers a few customers, then half, then all, and the service is switched off. One app is left.

**Act 3: a cheaper way to do a job**

7. **The system finds a shorter path.** A report on what an account is worth asks for a price for every holding, which can be 19 calls. The system works out a way to do it in 3. That is compared with the old way too, and used only once every total has matched.

## The moment that matters

This is step 2, from a real run:

```text
  Java 1.0 got 819 prices wrong. No customer saw them, because only Python's answers
  were sent back.
  Here's one, asked directly: 732.98 GBP is exactly 916.225 USD, half a penny.
    Python 1.0 says 916.22   Java 1.0 says 916.23
```

The Java version had passed all of its own tests, because none of them tried an amount that lands on exactly half a penny. (The mistake was planted for the demo, but it is an easy one to make for real.) Comparing the two on live requests found it, and the case became a new test.

![Java is asked too, and caught disagreeing, while customers get Python's answer](../docs/articles/images/storyboard/stage-1-shadow.svg)

In the picture, **shadow** means asked, compared and thrown away. The **gate** is the check that must pass before Java may answer anyone. The long names, starting `pkg:`, are how the system names each version.

## Who decides

You do. After the first comparison, which you start by hand, the system proposes each move and shows the evidence for it. The part that does this is called the **governor**. It can't approve its own proposals, and every decision is recorded with who made it and why.

## Worth knowing

| Command | What it does |
|---|---|
| `./pricing-demo tour` | The whole story |
| `./pricing-demo decisions` | Every decision so far, with its evidence |
| `./pricing-demo picture` | Draws how the system changed shape, from its own records |
| `./pricing-demo quote 10.02` | Asks for one price, and says which version answered |
| `./pricing-demo help` | Every command |

Look at the decisions and the picture before you run `down`, which clears the records.

## Where next

- **Why it works this way:** [the article](../docs/articles/what-this-demo-shows.md)
- **The story with no commands:** [one call, many homes](../docs/story.md)
- **Do each step yourself:** [the guide](../docs/guide.md), about 45 minutes
- **Every command, setting and record:** [the demo in detail](DETAILS.md)
- **The next demo:** [Reshaping the pipeline](../docs/articles/reshaping-the-pipeline.md), where the system redraws a whole nightly report
