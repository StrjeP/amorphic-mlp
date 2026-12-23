# Trying it on a newcomer

This is for whoever runs the test. **Don't show this page to the person trying it,** because it has the answers.

The aim of the tidying is that somebody who knows none of the ideas can follow the first demo without asking. The people who built it can't judge that. One new person, watched for half an hour, can.

You are testing the demo, not the person. Say so to them at the start.

## Who to ask

Somebody who writes software and is at home in a terminal, but hasn't heard about this project. One person is enough to begin with. Fix what they find before you ask the next, or the second person will only trip in the same places.

## Before they start

Their computer needs Docker, curl, jq and git, with ports 8080, 8000 and 8090 free. The first run is slow, because Docker builds something new at several points along the way. So let the tour run once by itself beforehand, without them watching, and clear up:

```bash
git clone https://github.com/StrjeP/amorphic-mlp.git
cd amorphic-mlp
./pricing-demo tour --no-pause
./pricing-demo down
```

## What to tell them

Only this:

> This project has a demo that explains itself. Please open the front page, then run the first demo's tour. It takes about ten minutes. Say out loud what you're thinking, above all when something is unclear. I won't help, because I want to see where it goes wrong.

## While they do it

Don't explain anything, even when they ask. Ask back: "What do you think it means?" Step in only if something is broken.

Write down:

- where they stop, go back, or read something twice
- each word they ask about, or use wrongly
- where they start pressing Enter without reading
- anything that surprises them, good or bad

## Afterwards, ask

Ask these before you explain anything. The right-hand column is for you.

| Ask | They have followed it if they say something like |
|---|---|
| What was the system doing, in your own words? | It moved the pricing from Python to Java, and then into the app, a little at a time |
| What went wrong on the way, and who noticed? | The first Java version got some prices wrong. Comparing it with Python caught it |
| Did any customer get a wrong price? How do you know? | No. Customers were only given Python's answers while Java was being checked |
| Who decided each move, and based on what? | The system proposed it, and I approved it, because the answers had matched |
| What happened at the end, with the account report? | The system found a way to do the same job with fewer calls, and proved it gave the same totals |
| Where did you get lost, or stop reading? | There is no right answer. This is the most useful one |
| What would you use this for? | Anything real, from their own work |

## What to do with it

- **They could answer the first four without help:** the first demo does its job. Record that in [what is finished, and what is left](whats-left.md), at step 4.
- **They couldn't:** the place where they got lost is the next thing to fix. If it was one word, explain it where it first appears. If it was the story, the tour has a step missing.

Write down what they said in their own words, not in the project's. If they found a better word for something, use theirs, and change [the glossary](terminology.md).
