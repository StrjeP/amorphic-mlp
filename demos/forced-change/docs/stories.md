# The stories in full

[The demo's page](../README.md) tells each story in a few lines. Here they are in full: what each one shows, the set-up, and what happens.

For why each step works, read [the deep dive](deep-dive.md).

## 1. Written once

*Read one change, and use it everywhere.*

### What it shows

- **The AI writes the change once.** You read one short set of rules, and not a separate change for every service.
- **Ordinary software applies it.** The same rules on the same code give the same result every time.
- **A close date doesn't lower the bar.** Each patched service must still show that it gives the right answers.

### The set-up

The fixed library has new names for some of the things it does, so each service's own code must change too. An AI could change them one at a time. You would then have several changes to read, and if you asked again you might get different ones.

### What happens

1. **Every service says what is inside it.** Five of the six contain the library. In one, it's hidden inside something bought from a supplier.
2. **The AI writes two rules.** What was called one thing is now called another. You can read them in a minute, and nothing can use them until you approve them.
3. **Ordinary software applies them to the first service.** The patched one is sent every request that the old one gets, and customers see only the old one's answers. After 120 requests, none is different, so you let it take over.
4. **The same rules patch a second service,** though somebody else wrote it in another way.
5. **It's only Wednesday, but it has had just 40 requests.** It needs 100, and the date doesn't change that. So its earlier requests are sent again to both, which makes 120. None is different, and it takes over.

```bash
./forced-change-demo tour
```

It takes about two minutes, and a minute or two more the first time, while it builds.

## 2. Caught on Thursday

*A fault found in one service is looked for in all of them.*

### What it shows

- **Passing every test isn't proof.** Real requests ask things that nobody thought to test.
- **A fault is corrected once.** You put the rules right, and not each service.
- **One catch protects every service.** The same fault was hiding in one that nobody suspected.

### The set-up

By Wednesday evening, three services are patched and in use. The fourth, `returns`, decides at the till whether something may be brought back, within 28 days. Its patched version has passed every test. It is still only being compared, and Friday is one day away.

### What happens

1. **On Thursday the two disagree.** The old `returns` and the patched one give different answers to 12 of the day's 30 requests. The system holds the patched one back, however close Friday is.
2. **You say which is right.** A receipt says 02/03/2027, and today is 4 March. The old one reads that as 2 March, and allows the return. The patched one reads it as 3 February, and refuses. The library's release notes never mentioned the change.
3. **The AI corrects the rules.** One rule changes: dates that people write are read with the day first. You approved the old rules and not these, so you are asked again.
4. **The new rules run on all four services.** Two come out exactly as they were. `returns` is different, as you would expect. So is `gift-cards`, which has been in use since Wednesday.
5. **Nobody had met that fault yet.** Every gift card so far ran out at the end of a month, and 31/03 can only be read one way. A card good until 01/04 would have been refused. Both services are compared again, and the corrected ones take over.

```bash
./forced-change-demo tour caught
```

It takes about two minutes, and asks you one question.

## 3. The one you can't patch

*A risk can be accepted, but only by a person, and only until a date.*

### What it shows

- **There is more than one way out.** When you can't fix something, you can still choose what it costs you.
- **A risk has a name and a date.** Somebody accepts it, for a short time, and that is on record.
- **Nobody has to remember.** When the date passes, the system asks again.

### The set-up

It is Friday, and four of the five services are patched. The last is `labels`, which prints labels in the warehouse. The library is hidden inside something bought from a supplier, so its code isn't yours to change. The supplier has no fix yet.

### What happens

1. **The system lays out three ways out.** Go back to an older version, turn `labels` off, or leave it running and accept the risk.
2. **Each has a price.** The older version can't print labels for things that keep for more than a week. Today that is 9 of the 80, which somebody would write by hand. Turned off, it would be all 80. Leaving it running costs no work, but the hole stays open.
3. **You choose.** Suppose that you accept the risk for a week. It's recorded with your name, for this one version only, until Friday 12 March.
4. **A week goes by.** On Monday the 8th nothing is asked, because the risk is still accepted. On Monday the 15th that has run out, and the system says that somebody must choose again.
5. **You go back to the older version.** Nothing in use contains the library any more.

```bash
./forced-change-demo tour friday
```

It takes about two minutes. The choice is yours, and what follows depends on it.

## 4. Can you show it?

*A change that can be made again can be checked.*

### What it shows

- **The change can be made again.** The same rules on the same code give exactly the same result, with no AI.
- **Tampering shows.** Change one word in the rules, and the check says which services no longer match.
- **The record says who and why.** Who approved each change, on what evidence, and why the first rules were withdrawn.

### The set-up

A year has passed. Somebody asks what the AI changed that week, who allowed it, and how you know. Asking the AI again would prove nothing, because it might answer differently.

### What happens

1. **You open the record.** It says when each service was patched, who approved it, and how many requests were compared.
2. **Every change is made again.** The rules are run on the original code, eight times in all. Each result is exactly the same as the one written down that week.
3. **Somebody changes one word.** In the recorded rules, "day first" becomes "month first". The check is run again. It names `returns` and `gift-cards`, which weren't made by those rules.
4. **The word is put back,** and all eight match again. The check has a limit: it can't tell whether a name was changed, because the records aren't signed.
5. **The hole is tried once more.** Every service in use refuses the very long date at once.

```bash
./forced-change-demo tour show
```

It takes about two minutes.
