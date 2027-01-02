# Trying it on a newcomer

This is for whoever runs the test. **Don't show this page to the person trying it,** because it has the answers.

The aim is that somebody who knows none of the ideas can pick a demo that interests them, and follow it without asking. The people who built it can't judge that. One new person, watched for half an hour, can.

You are testing the demo, not the person. Say so to them at the start.

## Who to ask

Somebody who writes software and is at home in a terminal, but hasn't heard about this project. One person is enough to begin with. Fix what they find before you ask the next, or the second person will only trip in the same places.

## Before they start

You don't know which demo they will pick, so get all five ready. Their computer needs git, Docker, curl, jq, python3 and Java 21, with ports 8080, 8000, 8090, 8200, 8300, 8400 and 8500 free.

A first run is slow, because it builds the programs. So run each tour once beforehand, without them watching. The pricing demo takes about eight minutes with its pauses, and the others a few minutes each:

```bash
git clone https://github.com/StrjeP/amorphic-mlp.git
cd amorphic-mlp
```

```bash
./pricing-demo tour --no-pause && ./pricing-demo down
```

```bash
./pipeline-demo tour simple --no-pause && ./pipeline-demo down
```

```bash
./agent-demo tour --no-pause && ./agent-demo down
```

```bash
./capacity-demo tour --no-pause && ./capacity-demo down
```

```bash
./forced-change-demo tour --no-pause && ./forced-change-demo down
```

## What to tell them

Only this:

> This project has five demos that explain themselves. Please open the front page, pick the demo that interests you most, and run its tour. Stop whenever you've had enough. Say out loud what you're thinking, above all when something is unclear. I won't help, because I want to see where it goes wrong.

## While they do it

Don't explain anything, even when they ask. Ask back: "What do you think it means?" Step in only if something is broken.

Write down:

- how long they take to pick a demo, and what they read first
- which one they pick
- whether they use a link back to an earlier demo, and whether it answers them
- where they stop, go back, or read something twice
- each word they ask about, or use wrongly
- where they start pressing Enter without reading
- anything that surprises them, good or bad

## Afterwards, ask

Ask these before you explain anything.

1. Why did you pick that one?
2. What was the system doing, in your own words?
3. What could have gone wrong, and what stopped it?
4. Who decided, and based on what?
5. Where did you get lost, or stop reading?
6. Was it too long? What would you leave out?
7. Would you try another? Which?
8. What would you use this for?

Only questions 2 to 4 have right answers. They have followed the demo's first tour if they say something like this:

| Demo | 2. What it was doing | 3. What could have gone wrong | 4. Who decided |
|---|---|---|---|
| **Currency prices** | Moving the pricing from Python to Java, and then into the app, a little at a time | The first Java version got some prices wrong. Comparing it with Python caught it, and customers were still getting Python's answers | I approved each move, because the answers had matched |
| **Sales report** | Finding a check that added nothing, and making the report without it | The board's report could have changed. Both ways ran for a week, and the reports matched | I did, for both teams, because the reports matched |
| **Customer messages** | Finding and testing a better instruction for the AI | A fix that helped more people than it harmed would have promised somebody money that it shouldn't. Testing it customer by customer caught it | The system held the unsafe ones back. I was asked only about one that had passed |
| **Disk filling up** | Seeing three weeks ahead that the disk would be full, and making room | The report wouldn't have arrived, or something still in use could have been deleted. The owners had said what must be kept, and it checked who was using it | I did, because the owners' rules allowed it |
| **Security fix** | Changing several services with one set of rules that an AI wrote | A patched service could have given different answers. It ran beside the old one first, on at least 100 requests | I approved the rules, and then each service, because the answers had matched |

## What to do with it

- **They could answer questions 2 to 4 without help:** that demo does its job. Record which one in [what is finished, and what is left](whats-left.md), at step 4.
- **They couldn't:** the place where they got lost is the next thing to fix. If it was one word, explain it where it first appears. If it was the story, the tour has a step missing. If it was an idea from an earlier demo, the link back is missing or in the wrong place.
- **They said that it was too long:** cut what they skipped, and not what you would skip.
- **They couldn't choose, or chose for the wrong reason:** the subjects on the front page need better words.

Write down what they said in their own words, not in the project's. If they found a better word for something, use theirs, and change [the glossary](terminology.md).
