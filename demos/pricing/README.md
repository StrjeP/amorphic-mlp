# Pricing demo: moving the work

Shows how logic can safely migrate between programming languages, from Python to Java, and then from a REST service to running in process. Leads to the system proposing a way to improve the application's performance itself.

The example is an app that quotes currency prices to customers.

## What it shows

- **The app's own code never changes.** It asks for a price in the same way throughout.
- **No customer gets a wrong price.** Every answer is checked, all the way through.
- **The system proposes, you decide.** It shows its evidence, and waits for your yes.
- **The specification gets better on the way.** It never said how to round half a penny. Moving the work brings that out, and the answer is written down.
- **It finds improvements too.** One job goes from 19 calls to 3, and nobody designed the change.

## 1. Moving the work

*You ask for something, and the system gets there safely.*

You have just taken charge of an app that quotes prices to customers. The app is in Java, but its prices come from a separate service, because the pricing was already written in Python. You want less to run, so you decide it should be one Java app.

Writing the pricing again in Java is fairly easy. Switching to it safely is the hard part.

1. **Java is compared with Python.** Both are asked for every price, but customers only get Python's. Java passed every test, and still hundreds of its prices differ: the two round half a penny in different ways.
2. **You say which is right.** Nobody had written it down, so the system can't tell. You choose Python's way, and it goes into the specification with a test. Python passes that test as it is. Java doesn't, so it is fixed, and now every answer matches.
3. **Java takes over.** It answers one customer in ten, then half, then everyone. Python is switched off.
4. **Java moves into the app.** This takes the only restart. It earns its place in the same way, but this time you approve the whole move at once. The system makes each step when it has the evidence, and one answer that differs would stop it. Then the separate service is switched off, and one app is left. Nothing needs the old version of the specification any more, so the system proposes withdrawing that too.

You need Docker, curl and jq. From the top of the repository:

```bash
./pricing-demo tour
```

It takes about eight minutes, and a few more the first time. Press Enter to approve each move.

## 2. A shortcut nobody designed

*Something new turns up, and the system finds a use for it.*

The app also works out what a customer's account is worth. It asks for a price for each holding that isn't in dollars, so a pension fund with 20 holdings takes 19 calls.

The team has added a converter that takes a whole list at once, but nothing uses it. You ask the system for a better way, and it works one out that takes 3 calls. It doesn't just switch to it. Both ways run side by side until the totals have matched often enough, and then you approve using the new one.

```bash
./pricing-demo tour shortcut
```

It takes about two minutes, and starts from one Java app, so you don't have to run the first story before it.

When you have finished, `./pricing-demo down` clears up.

## Go further

- [The deep dive](docs/deep-dive.md): why each step works, and what each part is called
- [The article](docs/article.md): the larger idea, with a picture of each step
- [The guide](docs/guide.md): do each step of both stories yourself, in about 45 minutes
- [The details](docs/details.md): every command, setting and record
- [The next demo](../pipeline/README.md): the system redraws a whole nightly report
