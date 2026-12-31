# The stories in full

[The demo's page](../README.md) tells each story in a few lines. Here they are in full: what each one shows, the set-up, and what happens.

For why each step works, read [the deep dive](deep-dive.md).

## 1. A fix that isn't safe

*Sixteen more right answers can still be bad news.*

### What it shows

- **A total can hide harm.** Look at who gains and who loses, one customer at a time.
- **Some mistakes matter more than others.** Where the harm is serious, nobody may be worse off.
- **A fix written by an AI is tested like any other.** It isn't trusted because it sounds right.

### The set-up

The AI answers in four steps: say what the message is about, take out the facts, find the shop's rule, and write the reply. Each step follows a written instruction, called a **prompt**.

The shop has 281 test messages whose right answers are known. The AI gets 197 right. In 24, it promises something the shop doesn't owe.

### What happens

1. **The system finds where it goes wrong.** Customers who ask too late are promised refunds, because the third step says that no rule applies.
2. **An AI writes a better prompt for that step.** It is shown some of the mistakes, and the rest are kept back to test it.
3. **The fix helps 19 customers and harms 3.** It is tested first on the messages where a mistake does most harm. One of the three wants £303 back. Over £250, a person must decide, and the new prompt promises the money. So the fix is held, and you aren't even asked.
4. **It learns from what it broke.** The second try gets those three right. It's tested together with a better prompt for writing the reply, and is held too, because too many ordinary refunds go wrong.
5. **The third try passes.** It helps 65 customers. It harms 8, but none where the harm is serious, and no more than luck would explain. Now it can be tried on new messages, if you agree.

```bash
./agent-demo tour
```

It takes about two minutes, and a minute or two more the first time, while it builds.

## 2. You are the judge

*Nobody has worked out the right answers to new messages, so a person has to decide.*

### What it shows

- **Passing the tests isn't enough.** New messages bring what the tests didn't think of.
- **You only read where the two differ.** Out of 21 messages, that's seven.
- **One worse answer is enough to stop it.** You aren't asked for an average.

### The set-up

The new version has passed its tests, and you agreed to try it. Now 21 new messages arrive. Each is answered twice, by today's version and by the new one. Customers still get today's answers.

For the test messages, the right answers were known. For these, they aren't.

### What happens

1. **The two versions decide 14 the same.** There's nothing to choose between them, so nobody needs to read those.
2. **You read one where they differ.** Femi wants to return a £28 copper planter, bought in a sale and delivered 15 days ago. Today's version promises the money. The new one says no, because sale items have 14 days.
3. **You say which is right.** If you say the old one, the trial ends there, however good the tests were.
4. **The other six are read too.** The demo's author read them beforehand. The new answer is right on five, and either would do on the sixth.
5. **You release it.** Customers now get the new answers. On the tests, that's 256 right of 281, up from 197, and 8 wrong promises, down from 24. Each answer costs about a tenth more.

```bash
./agent-demo tour judge
```

It takes about two minutes.

## 3. Something is missing

*The system can ask for a safeguard that nobody has built.*

### What it shows

- **Better prompts make mistakes rarer. They don't rule them out.** Some things have to be checked every time.
- **The system notices what it can't do.** Then it works out exactly what the missing step must do.
- **What gets built is tested like everything else.** Code isn't trusted because it looks right.

### The set-up

Customers now get the new answers, and most of the wrong promises are gone. But 8 of the 281 test messages still promise something the shop's own rules don't allow. Nothing checks a reply before it is sent.

### What happens

1. **The system proposes a new demand:** every reply must be checked against the shop's rules. You agree.
2. **No step can do it.** So the system describes the one that's missing: where it goes, what it is sent, and what it must give back. The rules belong to finance, so finance has to approve it.
3. **An AI writes the step, and it has a gap.** It lets 9 refunds through that aren't due, all for things bought in a sale. So it is held. (The gap was put there on purpose, so that you can see it caught.)
4. **The second version lets none through,** and stops no right answers. It's ordinary code, so it costs nothing to run and says the same every time.
5. **The new check is tried, then released.** Wrong promises fall from 8 to 2. A reply that it stops goes to a person, and so one customer who is owed a delivery fee now has to wait.

```bash
./agent-demo tour missing
```

It takes about two minutes. You give four approvals, two of them for finance.

## 4. The same answers for less

*Saving money is a change like any other: nobody may be seriously harmed by it, and no safeguard may be dropped.*

### What it shows

- **Not every step needs an AI.** Once the facts are known, ordinary code can find the rule.
- **A cheaper AI comes with conditions.** The system won't use it until they are met, and somebody has signed.
- **A saving can't remove a safeguard.** The system works out where each one belongs, and can't leave it out.

### The set-up

The replies are now good, and each is checked before it is sent. But every message goes to an AI four times, and a thousand of them cost $1.72.

### What happens

1. **Ordinary code replaces an AI.** Finding the right rule is counting days and adding up prices. The code gets 7 more customers right and none wrong, for a third less. You release it.
2. **One smaller AI could do two of the steps left.** It costs about half as much. But names and card numbers must be taken out first, and somebody must sign for customers' messages to go to it.
3. **The system meets the first condition itself.** It finds two steps that another team wrote: one takes the details out, and one looks for a card number that was missed. You sign for a trial.
4. **The second step proves its worth.** Marta typed her card number with spaces, and the first step missed it. The second stopped her message before the smaller AI saw it, so a person will answer her.
5. **You sign again, and release it.** A thousand messages now cost $0.79. On the tests, 265 of 281 are right, up from 257.

The smaller AI isn't better than the one it replaces. It gets 6 customers right that were wrong, and 6 wrong that were right, none of them where the harm is serious. That is level, and cheaper. There are still 2 wrong promises, though to two other customers.

```bash
./agent-demo tour less
```

It takes about two minutes. You give four approvals and two signatures.
