# The forced change demo: a step-by-step guide

You are in charge of a shop's six small services. They all work, and nobody wants to touch them. On Monday a notice
arrives about a library, a ready-made piece of software that others are built from. It has a security hole, and everything
that contains it must be patched by Friday.

New here? [The demo's short page](../forced-change-demo-env/README.md) takes five minutes, and says what this is about.

In the fixed library, some of the names that other code calls it by have changed, so each service's code must change too. An AI writes that change once, as a
short set of rules called a **rewrite**. From then on no AI is needed. The same rewrite on the same code gives the same
result every time, so the change can be read, corrected in one place, and checked long afterwards.

You will see the system:

1. find every build that contains the library, even inside a supplier's;
2. apply one rewrite to four services, and make each patched build earn its place;
3. catch a wrong answer that every test had missed;
4. correct the rewrite once, and find the same fault in a service nobody suspected;
5. ask you what to do about the one service that can't be patched;
6. make every change again, and show that the result is the same to the last byte.

Allow about 25 minutes, or seven for the [narrated tour](#the-short-version-a-narrated-tour). Every output below is real,
captured on 20 December 2026. The requests are made up the same way every time, so your figures will match. The AI's work
was recorded beforehand: **no AI is called**, and nothing is spent. For the why behind it, read
[the article](articles/patched-by-friday.md).

## Words you will see in the output

You don't need to learn these now: come back when you meet one.

| Word | What it means here |
|---|---|
| **rewrite** | The set of rules that makes the change. In the commands, `rewrite` works with it |
| **proved** | The rewrite did what its examples say, and left alone what it should |
| **build** | A service made ready to run. Its short code, such as `7d151862`, is a fingerprint: the same code means the same build, to the last byte |
| **serving** | The build whose answers are used |
| **on trial** | Sent the same requests as the one serving, and only compared |
| **recorded cases** | Tests: requests whose right answers are written down. Every build must get them all right |
| **replay** | Send the requests from before again, to compare more of them sooner |
| **evidence** | How many requests were compared, and how many were answered differently |
| **withdrawn** | Not to be used again, with the reason kept |
| **tokens** | How an AI's work is measured and charged for |
| **governor** | The part of the system that weighs the evidence and says what comes next. A person decides |
| `pkg:...` | The full name of something the system keeps track of |

## Before you start

You need **Java 21**, **curl** and **jq**, and port **8500** free (set `APP_PORT` to use another). There is no Docker and
no account with an AI provider. Run every command from the top of the repository.

The first command builds the app and starts it, which takes a minute or two the first time.

## The short version: a narrated tour

```bash
./forced-change-demo tour
```

The tour tells the same story with less to read. You approve the rewrite and each patched service by pressing Enter, and you
are asked two questions. It always starts afresh, and the detail goes to `forced-change-demo-env/.run/tour.log`.

Before following the rest of this guide, stop it and clear what it recorded. The next command starts afresh:

```bash
./forced-change-demo down
```

## 1. Monday: where is it?

```bash
./forced-change-demo notice
```

```text
Monday 1 March 2027: a notice arrives
  tidy-dates has a hole in it. A very long date keeps it busy for ever.
  Fixed in tidy-dates 1.5. Everything that contains it must be patched by Friday 5 March 2027.

  What contains it:
    checkout     customers  build 7d151862  uses tidy-dates 1.4
    delivery     customers  build 60678c66  uses tidy-dates 1.4
    gift-cards   staff      build 8ea928fd  uses tidy-dates 1.4
    returns      staff      build bd4a5091  uses tidy-dates 1.4
    labels       warehouse  build 4b974076  uses labelkit 1.0 (LabelKit Ltd), which uses tidy-dates 1.4

  Not affected: stock-count.
  5 of 6 running builds contain it.
```

Every build says what is inside it, so this is read from the builds themselves and not from a list that somebody keeps.
Five of the six contain the library. One of them, `labels`, has it inside a supplier's library, which a list of what your
own code uses would miss.

The hole is real, so you can try it. This asks a copy of `checkout` for a date 60 digits long:

```bash
./forced-change-demo hole checkout
```

```text
checkout is asked for a date 60 digits long
  before the notice, serving now  build 7d151862  NO ANSWER after 3 seconds, so it was stopped

  Each digit more takes it about twice as long, so it would be busy for hundreds of years.
  Each was asked in a program of its own. The services that are running were not touched.
```

The old library checks a date's shape with a pattern that tries every way of splitting up a long run of digits. Thirty
digits take it about half a minute.

A day passes each time you send a day's requests:

```bash
./forced-change-demo run 2027-03-01
```

```text
Monday 1 March 2027: a day's requests
  service      used by    requests   right
  checkout     customers       120     120
  delivery     customers        40      40
  gift-cards   staff             6       6
  returns      staff            30      30
  labels       warehouse        80      80
  stock-count  warehouse        20      20

  296 of 296 answered right.
```

## 2. What's the plan?

```bash
./forced-change-demo plan
```

```text
What's the plan?
  Goal: nothing running contains tidy-dates 1.4.
  The rewrite: not written.

  The plan (pkg:plan/tidy-dates-upgrade?hash=35c9e08c287a), weighed in the AI's tokens:
    1. the AI writes a rewrite from tidy-dates 1.4 to tidy-dates 1.5, from the release notes   4,207 tokens
    2. prove the rewrite: its examples, what it must leave alone, and a second run that finds nothing
    3. a person reads the rewrite and approves it by name, before it is used anywhere
    4. patch checkout with the rewrite, then build it and put it on trial (customers)
    5. patch delivery with the rewrite, then build it and put it on trial (customers)
    6. patch gift-cards with the rewrite, then build it and put it on trial (staff)
    7. patch returns with the rewrite, then build it and put it on trial (staff)

  It spends 4,207 tokens. It chose to reuse: one rewrite, then each service patched with it, because that costs fewest tokens.
  Changing each by itself would cost about 5,340 tokens (recorded for checkout and returns; estimated for delivery and gift-cards, as the average of the recorded ones).

  No plan for labels (warehouse): its own code doesn't use tidy-dates 1.4; the library is inside a supplier's, so no rewrite changes that. A person chooses a way out: ways labels.
```

The goal is something that must be true of the whole system. The planner, the part that works out how to get there, chooses
the steps from what each one needs and gives, and what it would cost in the AI's work (counted in tokens). Nobody told it to write one rewrite and use it four times.

There is no plan for `labels`. That one waits for Friday.

## 3. One change, written once

```bash
./forced-change-demo rewrite write
```

```text
The rewrite the AI wrote, taken from its recording. The demo never calls a model.
  pkg:rewrite/tidy-dates-upgrade@1.0
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 4207 tokens (once)
    state                  written
    used on                nothing yet
```

Read it. This is all of it:

```bash
./forced-change-demo rewrite show
```

```text
pkg:rewrite/tidy-dates-upgrade@1.0, all of it
  type: specs.openrewrite.org/v1beta/recipe
  name: tidy.UpgradeTidyDates
  displayName: Upgrade tidy-dates to 1.5
  description: Migrates tidy-dates method renames for version 1.5.
  recipeList:
    - org.openrewrite.java.ChangeMethodName:
        methodPattern: tidy.Dates parseIso(String)
        newMethodName: readIso
    - org.openrewrite.java.ChangeMethodName:
        methodPattern: tidy.Dates parse(String)
        newMethodName: read
```

The rewrite is for [OpenRewrite](https://docs.openrewrite.org/), an open source tool that changes Java code by rule. This
one only names methods: what used to be called `parseIso` is now `readIso`, and `parse` is now `read`. It has no program in
it, and the demo refuses one that does.

Before it may be used, it is proved:

```bash
./forced-change-demo rewrite prove
```

```text
Proved against its examples, and one more it must leave alone
  pkg:rewrite/tidy-dates-upgrade@1.0
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 4207 tokens (once)
    state                  proved (2 examples changed as said, 2 left alone, and a second run found nothing to do)
    approved by            nobody yet, so it can't be used
    used on                nothing yet
```

Each example has code before and after the change. One more is the demo's own, to check that code which has nothing to do
with the library is left alone.

A proof isn't permission. Somebody has to read the rewrite and say, by name, that it may be used. Until then it is refused:

```bash
./forced-change-demo rewrite approve
```

```text
Approved by you, so it may be used. Any later version needs an approval of its own.
  pkg:rewrite/tidy-dates-upgrade@1.0
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 4207 tokens (once)
    state                  approved (2 examples changed as said, 2 left alone, and a second run found nothing to do)
    approved by            you, on Monday 1 March 2027
    used on                nothing yet
```

It is recorded under `you`. Put `DEMO_APPROVER="Ann"` in front of a command to record another name. The approval is for this
version alone.

Now apply it to the first service. No AI is involved from here on:

```bash
./forced-change-demo rewrite apply checkout
```

```text
checkout: the rewrite applied, with no AI. The patched build starts with no evidence; the one serving goes on answering.
  pkg:rewrite/tidy-dates-upgrade@1.0
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 4207 tokens (once)
    state                  approved (2 examples changed as said, 2 left alone, and a second run found nothing to do)
    approved by            you, on Monday 1 March 2027
    used on                checkout, 0 tokens each
      checkout: without a rewrite, the AI changing it cost 1419 tokens
  checkout
    build serving before   7d151862
    patched build          e6377185, made by rewrite 1.0
    recorded cases         4 of 4 right
    requests compared      0 (100 needed), 0 answered differently
    Not yet: it needs more requests compared.
```

```bash
./forced-change-demo rewrite show checkout
```

```text
checkout: what rewrite 1.0 changed. Every other line is as it was.
  - LocalDate day = Dates.parseIso(orderedOn).plusDays(2);
  + LocalDate day = Dates.readIso(orderedOn).plusDays(2);
```

The old build goes on answering customers. The patched one is sent the same requests, and only compared. It needs 100
comparisons, and Tuesday brings them:

```bash
./forced-change-demo run 2027-03-02
```

```text
Tuesday 2 March 2027: a day's requests
  service      used by    requests   right
  checkout     customers       120     120
  delivery     customers        40      40
  gift-cards   staff             6       6
  returns      staff            30      30
  labels       warehouse        80      80
  stock-count  warehouse        20      20

  296 of 296 answered right.
  checkout: the patched build was sent the same 120 and answered 0 differently.
```

```bash
./forced-change-demo take-over checkout
```

```text
  checkout: the patched build e6377185 now serves, approved by you.
```

Ask both builds for the very long date again. The patched one refuses it at once:

```bash
./forced-change-demo hole checkout
```

```text
checkout is asked for a date 60 digits long
  before the notice              build 7d151862  NO ANSWER after 3 seconds, so it was stopped
  serving now                    build e6377185  refused: Too long to be a date

  Each digit more takes it about twice as long, so it would be busy for hundreds of years.
  Each was asked in a program of its own. The services that are running were not touched.
```

## 4. Used again

`delivery` was written by somebody else, who calls the library another way. The same rewrite handles it:

```bash
./forced-change-demo rewrite apply delivery
```

```bash
./forced-change-demo rewrite show delivery
```

```text
delivery: what rewrite 1.0 changed. Every other line is as it was.
  - return orderedOn.stream().map(Dates::parseIso).min(Comparator.naturalOrder()).orElseThrow();
  + return orderedOn.stream().map(Dates::readIso).min(Comparator.naturalOrder()).orElseThrow();
```

`gift-cards` is next, and then Wednesday:

```bash
./forced-change-demo rewrite apply gift-cards
```

```bash
./forced-change-demo run 2027-03-03
```

```text
Wednesday 3 March 2027: a day's requests
  service      used by    requests   right
  checkout     customers       120     120
  delivery     customers        40      40
  gift-cards   staff             6       6
  returns      staff            30      30
  labels       warehouse        80      80
  stock-count  warehouse        20      20

  296 of 296 answered right.
  delivery: the patched build was sent the same 40 and answered 0 differently.
  gift-cards: the patched build was sent the same 6 and answered 0 differently.
```

Neither has been asked enough. `delivery` gets 40 requests a day, and `gift-cards` gets six. The deadline doesn't change how
much is needed, so the evidence has to come faster: what each was asked before is sent again, to both builds.

```bash
./forced-change-demo replay delivery
```

```text
delivery: the requests it was sent before, sent again to the original and the patched build
  delivery
    build serving before   60678c66
    patched build          8f590fa6, made by rewrite 1.0
    recorded cases         3 of 3 right
    requests compared      120 (100 needed), 0 answered differently
    It has earned it, and may take over.
```

```bash
./forced-change-demo replay gift-cards
```

```text
gift-cards: the requests it was sent before, sent again to the original and the patched build
  gift-cards
    build serving before   8ea928fd
    patched build          2dcab5dc, made by rewrite 1.0
    recorded cases         4 of 4 right
    requests compared      120 (100 needed), 0 answered differently
    It has earned it, and may take over.
```

Both have earned their place:

```bash
./forced-change-demo take-over delivery
```

```text
  delivery: the patched build 8f590fa6 now serves, approved by you.
```

```bash
./forced-change-demo take-over gift-cards
```

```text
  gift-cards: the patched build 2dcab5dc now serves, approved by you.
```

The last of the four is `returns`:

```bash
./forced-change-demo rewrite apply returns
```

```text
returns: the rewrite applied, with no AI. The patched build starts with no evidence; the one serving goes on answering.
  pkg:rewrite/tidy-dates-upgrade@1.0
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 4207 tokens (once)
    state                  approved (2 examples changed as said, 2 left alone, and a second run found nothing to do)
    approved by            you, on Monday 1 March 2027
    used on                checkout, delivery, gift-cards, returns, 0 tokens each
      checkout: without a rewrite, the AI changing it cost 1419 tokens
      delivery: without a rewrite, the AI changing it cost (never recorded)
      gift-cards: without a rewrite, the AI changing it cost (never recorded)
      returns: without a rewrite, the AI changing it cost 1251 tokens
  returns
    build serving before   bd4a5091
    patched build          c70ad3e5, made by rewrite 1.0
    recorded cases         4 of 4 right
    requests compared      0 (100 needed), 0 answered differently
    At 30 requests a day that is 4 more days. Replay the 90 it was sent before.
```

It passes all its recorded cases, the tests it was given. It only needs more requests.

## 5. Thursday: caught

`returns` decides at the till whether something may be brought back, within 28 days of buying it.

```bash
./forced-change-demo run 2027-03-04
```

```text
Thursday 4 March 2027: a day's requests
  service      used by    requests   right
  checkout     customers       120     120
  delivery     customers        40      40
  gift-cards   staff             6       6
  returns      staff            30      30
  labels       warehouse        80      80
  stock-count  warehouse        20      20

  296 of 296 answered right.
  returns: the patched build was sent the same 30 and answered 12 differently.
    02/03/2027, 2027-03-04: should be allowed, the patched build says refused
    04/02/2027, 2027-03-04: should be allowed, the patched build says refused
    10/02/2027, 2027-03-04: should be allowed, the patched build says refused
    and 9 more

  returns: held. 12 of 30 requests were answered differently by the patched build.
    Waiting costs:      the hole stays open one more day, on a service staff use (30 requests a day).
    Letting it go costs: a different answer to about 12 in every 30 requests.
    A close date doesn't change what counts as evidence, so it stays held.
    Next: ./forced-change-demo rewrite withdraw returns
```

Everybody got the right answer, because the old build is the one answering. The patched one disagrees on 12 requests of 30.
Look at the first: bought on `02/03/2027`, brought back on 4 March.

- The old library reads the day first. That is **2 March**, two days ago, so the return is allowed.
- The fixed library tries the month first. That is **3 February**, 29 days ago, so it would be refused.

The fixed library's release notes don't mention this. (The library was made that way on purpose, for this story.) The AI was
given the notes, so nothing warned it, and no recorded case had a date that showed it.

The governor holds the build and puts both costs side by side: what another day of waiting means, and what letting it go
would. You say that the old answer is the right one:

```bash
./forced-change-demo rewrite withdraw returns
```

```text
The build from before was right, says you, so the rewrite is withdrawn
  pkg:rewrite/tidy-dates-upgrade@1.0
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 4207 tokens (once)
    state                  withdrawn
    approved by            you, on Monday 1 March 2027
    because                returns was asked 02/03/2027, 2027-03-04, and the patched build said refused where the right answer is allowed
    used on                checkout, delivery, gift-cards, returns, 0 tokens each
      checkout: without a rewrite, the AI changing it cost 1419 tokens
      delivery: without a rewrite, the AI changing it cost (never recorded)
      gift-cards: without a rewrite, the AI changing it cost (never recorded)
      returns: without a rewrite, the AI changing it cost 1251 tokens

  7 request(s) join the recorded cases of returns, which every later build must get right:
    02/03/2027, 2027-03-04: allowed
    04/02/2027, 2027-03-04: allowed
    10/02/2027, 2027-03-04: allowed
    and 4 more

  Every service this rewrite patched is now in doubt: checkout, delivery, gift-cards, returns.
```

Two things happened. What was caught is now a recorded case, so no later build can make that mistake again. And the rewrite
was withdrawn, so every service it patched is in doubt, including the three already serving:

```bash
./forced-change-demo today
```

```text
Thursday 4 March 2027. One day left
  checkout: patched, but by rewrite 1.0, which was withdrawn. It may have the same fault.
    Next: ./forced-change-demo rewrite write
  delivery: patched, but by rewrite 1.0, which was withdrawn. It may have the same fault.
    Next: ./forced-change-demo rewrite write
  gift-cards: patched, but by rewrite 1.0, which was withdrawn. It may have the same fault.
    Next: ./forced-change-demo rewrite write
  returns: its patched build was made by rewrite 1.0, which was withdrawn.
    Next: ./forced-change-demo rewrite write
  labels: can't be patched here: the library is inside a supplier's. Somebody must choose a way out.
    Waiting costs:      the hole stays open one more day, on a service used in the warehouse (80 requests a day).
    Next: ./forced-change-demo ways labels

  Still running the old library: 2. Patched by a withdrawn rewrite, and serving: 3.
```

## 6. One catch, every service

The AI was told what its rewrite had missed, and wrote the next version:

```bash
./forced-change-demo rewrite write
```

```bash
./forced-change-demo rewrite show
```

```text
pkg:rewrite/tidy-dates-upgrade@1.1, all of it
  type: specs.openrewrite.org/v1beta/recipe
  name: tidy.UpgradeTidyDates
  displayName: Upgrade tidy-dates to 1.5
  description: Migrates tidy-dates method renames for version 1.5.
  recipeList:
    - org.openrewrite.java.ChangeMethodName:
        methodPattern: tidy.Dates parseIso(String)
        newMethodName: readIso
    - org.openrewrite.java.InlineMethodCalls:
        methodPattern: tidy.Dates parse(String)
        replacement: tidy.Dates.read(arg0, tidy.DateOrder.DAY_FIRST)
```

One rule is different. A date written by a person is now read with the day first. (The AI's first try at this version was
refused, because one of its own examples was wrong. The tokens for both tries are counted.)

```bash
./forced-change-demo rewrite prove
```

Your first approval doesn't cover this version, so it needs one of its own:

```bash
./forced-change-demo rewrite approve
```

```text
Approved by you, so it may be used. Any later version needs an approval of its own.
  pkg:rewrite/tidy-dates-upgrade@1.1
    reads code using       pkg:library/tidy-dates@1.4, writes code using pkg:library/tidy-dates@1.5
    written by             gemini-3.8-flash, 14955 tokens (once)
    state                  approved (2 examples changed as said, 2 left alone, and a second run found nothing to do)
    approved by            you, on Thursday 4 March 2027
    used on                nothing yet
```

Now it goes back over all four services, starting from each one's original code:

```bash
./forced-change-demo rewrite again
```

```text
The new rewrite goes back over every service, from its original code
  checkout     the same build as before. Nothing to do.
  delivery     the same build as before. Nothing to do.
  gift-cards   A DIFFERENT BUILD. The one serving was made by the withdrawn rewrite, and has been live.
  returns      a different build, in place of the one that was held.

  Each different build starts with no evidence:

  gift-cards
    build serving before   2dcab5dc (patched too, by a rewrite since withdrawn)
    patched build          c6c2596d, made by rewrite 1.1
    recorded cases         4 of 4 right
    requests compared      0 (100 needed), 0 answered differently
    At 6 requests a day that is 17 more days. Replay the 126 it was sent before.
  returns
    build serving before   bd4a5091
    patched build          07fb3aa5, made by rewrite 1.1
    recorded cases         11 of 11 right
    requests compared      0 (100 needed), 0 answered differently
    At 30 requests a day that is 4 more days. Replay the 120 it was sent before.
```

`checkout` and `delivery` come out exactly as they were, so there is nothing to test again. But **`gift-cards` is
different**. It had the same fault, and it has been serving since Wednesday.

It passed on 120 requests, because every card it was asked about ran out at the end of a month, and there is no month 28, 30
or 31 to mistake it for. Nobody had met the fault yet. It was found because the mistake was in one place, and that
place knew where it had been used.

Its new build has to earn its place too:

```bash
./forced-change-demo replay gift-cards
```

```text
gift-cards: the requests it was sent before, sent again to the original and the patched build
  gift-cards
    build serving before   2dcab5dc (patched too, by a rewrite since withdrawn)
    patched build          c6c2596d, made by rewrite 1.1
    recorded cases         4 of 4 right
    requests compared      126 (100 needed), 0 answered differently
    It has earned it, but nothing it was asked tells it from the build it would replace. Add a case that does.
```

Nothing it has been asked can tell the good build from the faulty one, and the demo says so. So add a case that does, a card
good until 1 April:

```bash
./forced-change-demo case gift-cards 01/04/2027 2027-03-04
```

```text
gift-cards is asked: 01/04/2027 2027-03-04
  The build from before the notice   accepted
  The build serving now              expired   WRONG
  The build on trial                 accepted

  It joins the recorded cases of gift-cards, which every later build must get right.
```

```bash
./forced-change-demo take-over gift-cards
```

```text
  gift-cards: the patched build c6c2596d now serves, approved by you.
```

And `returns`, on the requests of the whole week:

```bash
./forced-change-demo replay returns
```

```text
returns: the requests it was sent before, sent again to the original and the patched build
  returns
    build serving before   bd4a5091
    patched build          07fb3aa5, made by rewrite 1.1
    recorded cases         11 of 11 right
    requests compared      120 (100 needed), 0 answered differently
    It has earned it, and may take over.
```

```bash
./forced-change-demo take-over returns
```

```text
  returns: the patched build 07fb3aa5 now serves, approved by you.
```

## 7. Friday: the one you can't patch

```bash
./forced-change-demo run 2027-03-05
```

```text
Friday 5 March 2027: a day's requests
  service      used by    requests   right
  checkout     customers       120     120
  delivery     customers        40      40
  gift-cards   staff             6       6
  returns      staff            30      30
  labels       warehouse        80      80
  stock-count  warehouse        20      20

  296 of 296 answered right.

  labels: can't be patched here: the library is inside a supplier's. Somebody must choose a way out.
    Waiting costs:      the hole stays open one more day, on a service used in the warehouse (80 requests a day).
    Next: ./forced-change-demo ways labels
```

The supplier of `labels` has no fix yet, and this is the last day. You have three ways out:

```bash
./forced-change-demo ways labels
```

```text
labels can't be patched here. The ways out:
  older: go back to version 0.9, from before the supplier's library.
    The hole:  closed
    It costs:  9 of today's 80 requests it can't do, so somebody does them by hand
    Evidence:  325 of the requests it can do compared (100 needed), none answered differently

  off: turn it off until the supplier has a fix.
    The hole:  closed
    It costs:  all 80 requests a day are done by hand

  accept: leave it running, and accept the risk until a date you name.
    The hole:  STAYS OPEN
    It costs:  nothing by hand. The risk: tidy-dates has a hole in it. A very long date keeps it busy for ever

  Nobody has chosen. Everything must be patched, or accepted by a person, by Friday 5 March 2027.
  Choose with: ./forced-change-demo choose labels older | off | accept <date>
```

The older version had to earn its place like the others. It prints labels for things that keep up to a week, and says when
somebody must write one by hand.

Accept the risk for a week, to see what that means:

```bash
./forced-change-demo choose labels accept 2027-03-12
```

```text
  labels: left running. The risk is accepted until Friday 12 March 2027, by you. After that the governor asks again.
```

```bash
./forced-change-demo today
```

```text
Friday 5 March 2027. The last day
  checkout: patched and serving.
  delivery: patched and serving.
  gift-cards: patched and serving.
  returns: patched and serving.
  labels: still has the hole. The risk is accepted until Friday 12 March, by you.

  Still running the old library: 1, with the risk accepted by a person until a date.
```

It is accepted by a person, by name, for this one build and until that date. Nobody has to remember to look at it again.
Run the next two Mondays:

```bash
./forced-change-demo run 2027-03-08
```

```bash
./forced-change-demo run 2027-03-15
```

```text
Monday 15 March 2027: a day's requests
  service      used by    requests   right
  checkout     customers       120     120
  delivery     customers        40      40
  gift-cards   staff             6       6
  returns      staff            30      30
  labels       warehouse        80      80
  stock-count  warehouse        20      20

  296 of 296 answered right.

  labels: still has the hole. The risk was accepted until Friday 12 March, by you. That has passed, so somebody must choose again.
    Waiting costs:      the hole stays open one more day, on a service used in the warehouse (80 requests a day).
    Next: ./forced-change-demo ways labels
```

The week is over, so you are asked again. This time, go back to the older version:

```bash
./forced-change-demo choose labels older
```

```text
  labels: the older version now serves, chosen by you.
```

```bash
./forced-change-demo notice
```

```text
Monday 1 March 2027: a notice arrives
  tidy-dates has a hole in it. A very long date keeps it busy for ever.
  Fixed in tidy-dates 1.5. Everything that contains it must be patched by Friday 5 March 2027.

  What contains it:
    nothing that is running

  Not affected: checkout, delivery, gift-cards, returns, labels, stock-count.
  0 of 6 running builds contain it.
```

Nothing running contains the library.

## 8. Can you show what was done?

Suppose an auditor asks, a year from now, what the AI changed. Asking the AI to do it again would prove nothing, since it
might answer differently. A rewrite can be run again:

```bash
./forced-change-demo audit
```

```text
The audit: each rewrite is run again on the original code, and the build compared with the one written down
  pkg:rewrite/tidy-dates-upgrade@1.0 (withdrawn), approved by you on Monday 1 March 2027
    checkout     written down e6377185, again e6377185  the same     switched on by you, serving now
    delivery     written down 8f590fa6, again 8f590fa6  the same     switched on by you, serving now
    gift-cards   written down 2dcab5dc, again 2dcab5dc  the same     switched on by you
    returns      written down c70ad3e5, again c70ad3e5  the same     never took over
  pkg:rewrite/tidy-dates-upgrade@1.1, approved by you on Thursday 4 March 2027
    checkout     written down e6377185, again e6377185  the same     switched on by you, serving now
    delivery     written down 8f590fa6, again 8f590fa6  the same     switched on by you, serving now
    gift-cards   written down c6c2596d, again c6c2596d  the same     switched on by you, serving now
    returns      written down 07fb3aa5, again 07fb3aa5  the same     switched on by you, serving now

  8 of 8 give exactly the same build again.
  Everything serving is a version of our own code, or that code changed by a logged rewrite.
```

Each use is done again from the rewrite as it was logged and the service's original code. The build has to be the one written
down at the time, byte for byte. The last line covers everything that is running: if somebody had edited a patched service by
hand, or altered a rewrite in the log, it would be named here.

It also shows both approvals: beside each version, who said it may be used, and beside each build, who switched it on.

The records aren't signed, so this can't catch somebody who rewrote all of them together.

One more check needs no records at all. Ask whatever serves now for the very long date:

```bash
./forced-change-demo hole
```

```text
Whatever serves now is asked for a date 60 digits long
  checkout     build e6377185  refused: Too long to be a date
  delivery     build 8f590fa6  refused: Too long to be a date
  gift-cards   build c6c2596d  refused: Too long to be a date
  returns      build 07fb3aa5  refused: Too long to be a date
  labels       build d3a415de  refused: Text '111111111111111111111111111111111111111111111111111111111111' could not be parsed at index 0

  None of them was kept busy.
  Each was asked in a program of its own. The services that are running were not touched.
```

## 9. What it took

```bash
./forced-change-demo took
```

```text
What it took
  checkout     patched on Tuesday 2 March, approved by you, after 120 requests compared
  delivery     patched on Wednesday 3 March, approved by you, after 120 requests compared
  gift-cards   patched on Thursday 4 March, approved by you, after 126 requests compared
               (a first patch, by rewrite 1.0, served from Wednesday 3 March until it was replaced)
  returns      patched on Thursday 4 March, approved by you, after 120 requests compared
  labels       went back to the older version on Monday 15 March, chosen by you
  stock-count  never contained it

  Still running the old library: 0.

  The AI wrote rewrite 1.0 (4,207 tokens) and rewrite 1.1 (14,955 tokens): 19,162 in all.
  Using them cost no tokens.
  Changing each service by itself would have cost about 5,340, so the rewrite was the dearer way.
  But the AI made that change to returns too, and it gets 7 of 11 recorded cases wrong.
```

Writing the rewrite cost the AI more than changing the four services one by one would have. In a shop this small, the tokens
don't pay for themselves, and the demo doesn't claim they do. (Two of those four changes were really recorded, and the other
two are taken as their average.)

The last line matters more. Changed one by one, `returns` has the same fault, and correcting it there would have told you
nothing about `gift-cards`.

## Clean up

```bash
./forced-change-demo down
```

This stops the app and removes what it wrote. The services' own code is never changed: the patched copies were in the run's
records.

## If something goes wrong

| What you see | What to do |
|---|---|
| The app doesn't start | Read `forced-change-demo-env/.run/app.log`. Port 8500 may be in use: `APP_PORT=8501 ./forced-change-demo up` |
| A command says something hasn't been done yet | The steps build on each other. `./forced-change-demo today` says where each service stands, and what comes next |
| Your figures differ | Something from an earlier run is still there. `./forced-change-demo down`, and start from step 1 |
| You want to see every command | `./forced-change-demo help` |

## Where next

- **Why it works this way:** [the article](articles/patched-by-friday.md)
- **Every command and file:** [the demo in detail](../forced-change-demo-env/DETAILS.md)
- **Every document, and who it is for:** [the map](README.md)
