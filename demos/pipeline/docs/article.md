# Reshaping the Pipeline: What the Data Pipeline Demo Shows

![Five demos, each building on the others](../../../docs/articles/images/series/series.svg)

Every night, four teams turn the day's orders from six shops into a sales report for the board. The report is right, but it costs more to make than it needs to, because each team checks and copies what the one before it has already checked and copied. This demo finds a shorter way to make the same report, across the work of all four teams, without the board ever getting a wrong one.

Amorphic systems are built to change their shape safely. The first demo, [Moving the work](../../pricing/docs/article.md), moves one job, pricing, from place to place, and each move is shown to be right on real requests before anybody depends on it. A person designs those moves. Only at the end does the system find a better way by itself, and it is a small one.

**This demo gives the system a whole pipeline to reshape.** A pipeline is a chain of steps, each handing its data to the next. Working out how the steps fit together becomes the system's job. The new shape then has to be earned twice: by evidence, gathered night by night, and from the people who own the work it changes.

What you will see:

- **Every step says what it needs and what it guarantees.** That is its **contract**. From the contracts, the system can say which steps add nothing, and who had already made sure.
- **A shorter way, found by the system.** The part called the **planner** reads the contracts and combines three teams' steps into one. The night's orders are read twice and copied once, where they were read eight times and copied three times.
- **Weeks of evidence.** The new pipeline runs beside the old one every night, and is only compared, which is called running in **shadow**. What its report must be, and by when, is written down as its **expectation**.
- **Every team has a say.** The part called the **governor** reads the evidence and proposes each change. Each team whose work changes must approve it, and then one more night has to go well.
- **A way back.** The old pipeline is kept until ordinary nights, Sundays, a month end and a quarter end have all gone well without it.
- **A change that is meant to differ.** A fix says beforehand which figures it will change, and anything else that changes counts against it.

To see it, run `./pipeline-demo tour` from the top of the repository, and then `./pipeline-demo tour refunds` for the last part. Each takes about two minutes, and they need Java 21, curl, jq and python3. The [step-by-step guide](guide.md) goes through the whole story by hand, with two nights that go wrong, which the tour leaves out. The nights are simulated and the data is made up, but every figure below is what the demo prints.

![The same report: eight passes and three copies, or two and one](images/cover.svg)

A few words in the pictures need explaining. A **pass** is one reading of the whole night's orders. **Dedupe** means taking out orders that were sent twice. **Join** means adding each customer's region to their orders. The long names starting `pkg:` are **addresses**, which name one version of a thing or one place.

## You have just taken charge

Intake collects the shops' files. Cleaning takes out orders that were sent twice. Enrichment adds each customer's region. Reporting adds up the sales in each region.

Each team checks the data it is handed before trusting it, and three of them keep a copy, so that a team can do its part again without asking the one before. Each team is being sensible with what it can see, and nobody can see the whole. To borrow from Melvin Conway, the pipeline has the shape of the organisation that built it. Nobody made a mistake.

You want three things. The pipeline should be cheaper to run. The board's report must never be wrong, and that has to be shown, night by night. And every change must be agreed by the teams whose work it touches.

## Seeing the whole

### Panel 1 · The pipeline as it is

![The pipeline as it is: four teams, nine steps, three staged copies](images/as-it-is.svg)

On the first night there are 2,125 orders, 60 of them sent twice, and the report covers five regions. Every step but the customer list reads the whole night's orders, and three of them keep a copy: eight passes and three copies for one report.

What each check finds travels with the data, all the way to the report. So the report itself shows that three teams made sure nothing was missing, and three made sure nothing was there twice.

### Panel 2 · Checks that add nothing

![Four checks add nothing: each confirms what an earlier step already made true](images/checks-add-nothing.svg)

The contracts are kept in the **catalogue**, the list of every step and version there is. The system goes through the pipeline one step at a time, keeping track of what is already certain. Four of the nine steps turn out to check something that an earlier step had already made sure of, and the system names that step and its team each time. Nobody had to know this beforehand, and nobody had to read another team's code.

### Panel 3 · A shorter way

![A shorter path, devised: one pass across three teams' lines](images/planned.svg)

The planner is given a goal, the night's report, and the contracts of the steps there are. It looks for the way with the fewest passes, and then the fewest copies. It leaves out the four checks that add nothing. It also sees that three of the steps that are left, one from each of three teams, deal with one order at a time. So they can be done together: each order is read once and goes straight through all three, and no copy is kept in between.

That combined step, called a **bundle**, crosses the lines between three teams. No team could have drawn it alone, and nobody did. What it needs and what it guarantees are worked out from the contracts of its parts, so it is held to the same standard as they were.

## Earning the change

### Panel 4 · Side by side

![Proved in shadow: both pipelines, every night, the same orders](images/shadow.svg)

A plan is only a plan until it has run. So from now on the planner's pipeline runs every night beside the teams' one, on the same orders. The board still gets the report from the teams' pipeline, which is the **live** one. The other report is kept in shadow, where it is compared and nobody relies on it.

Both must meet the same expectation: nothing missing, nothing counted twice, there by 06:00, and given up on at 07:00. The planner's pipeline must also make exactly the live report, seven nights in a row. The comparison uses a **hash**, a short fingerprint of a file, which is the same only if the files are the same.

It manages all seven. On the 11th a till left the amount off three orders, and Intake's check stopped both pipelines. The board had no report that night, which is better than a wrong one, and the night doesn't count for or against either pipeline.

### Panel 5 · Every team agrees

![Every team agrees, one more night, and the name moves](images/publish.svg)

The governor now proposes that the new pipeline takes over. It replaces steps owned by all four teams, so the proposal waits for each of them, and each approval is recorded with the evidence that team was shown.

Then one more night has to go well, and it doesn't. On the 13th the new pipeline starts late, and by 07:00 there is still no report from it. Nothing has failed, and there is no error to notice. It is found because a report was expected and hadn't come. The board has its report on time all the same, from the teams' pipeline. The approvals were given before this happened, so the teams are asked again. They approve, and the 14th goes well.

Taking over is a small thing when it comes. The live report is a name that points to a file, and now the name points to the file the new pipeline has already made and the governor has already compared. Nothing is made again, so the board gets exactly what was shown to be right.

### Panel 6 · The old pipeline, just in case

![The old pipeline held as the fallback, cycle by cycle, then let go](images/fallback.svg)

The teams' pipeline is now the **fallback**. It keeps running, it is the one being compared, and going back to it would be the same small move the other way.

How long should it be kept? A pipeline that has run well for a week of ordinary nights has not yet met a Sunday, a month end or a quarter end, and any of these can be different. So each kind of night is counted by itself, and the fallback is let go for that kind once enough of them have gone well without it. On a night when it is no longer needed, it doesn't run at all. The numbers are kept small, for the demo.

### Panel 7 · Switched off

![Retired: the old pipeline, and the staging nothing uses any more](images/retired.svg)

On the 31st the month and the quarter both end well, and the fallback isn't needed for anything. The governor asks all four teams whether it can go, and they agree.

Then there are the copies. The place where a team keeps its copy is its **staging**, and a staging place can go once nothing that still runs uses it and the team that owns it agrees. Cleaning's and Enrichment's go. Intake's stays, because the new pipeline still puts the shops' orders there.

## When the answer is meant to change

### Panel 8 · A change that is meant to differ

![A fix meant to differ: each changed row explained, signed off, or not](images/differs.svg)

In January the tills start sending refunds in the same files as sales. Every check passes, because a refund looks like any other order. A week later Reporting finds that refunds are being counted as sales, and fixes it. The fix is meant to change the report, so asking whether the two reports are the same is the wrong question.

Instead, the fix says beforehand what it will change and why: the sales figure, wherever an order is marked `refund = true`. Each night, every row that differs from the live report goes one of three ways:

- **The rule explains it.** That is what was expected.
- **It is a figure the fix said would change, but the rule doesn't explain how much.** It waits for a person.
- **It is something the fix never said would change.** That counts against the fix.

On the 12th one shop's old till writes `yes` for a refund, where the others write `true`. The fix takes the refund off, as it should, but the rule doesn't cover it, and 312.60 in Scotland is left unexplained. That night is held until Reporting, who own the report, check the figure and say it is right.

### The past, corrected

![History corrected by moving names: nothing built twice](images/corrected.svg)

The fix was shown to be right over three nights, but the reports before it still counted refunds as sales. So the fixed pipeline makes those earlier reports again, in shadow, and each is compared with the one the board was given. The governor proposes correcting them, Reporting approves, and each night's live name moves to the fixed report. As before, nothing is made again once it has been compared.

The 50 rows that changed are kept as tests. Any later version must get the same figures from the same nights' orders.

## What carries over, and what is new

| | Moving the work | Reshaping the pipeline |
|---|---|---|
| What changes shape | Where one job is done | How a whole pipeline is put together |
| Who works out the new shape | A person designs the moves, and the planner finds one better way at the end | The planner, for the whole pipeline, across four teams' work |
| What shows it is right | Every answer, compared on real requests | Every night's report, compared, and held to an expectation with a time on it |
| Who approves | One person | Every team whose work it changes |
| Taking over | Requests are sent somewhere else | The report's name moves to a file already compared |
| Going back | Requests are sent back | The old pipeline is kept until each kind of night has gone well without it |
| When the answer should change | Not covered | The fix says what will differ, a person checks what it can't explain, and the past is corrected |

The moves are the same ones: run beside, compare, take over, keep a way back, switch off. Each is proposed by the governor from the evidence, and approved by people. What is new is how much of the shape the planner draws, and whose work it crosses. The planner proposes the shape, and the evidence and the teams decide whether it has been earned.

## What it does not show yet

The demo keeps some things simple, and they are worth saying plainly:

- The nights are simulated and the data is made up, so the timings are only illustrative. What goes wrong (the two till faults, the late night, and refunds counted as sales) was planted.
- The four teams are played by you. In the tour, one press of Enter approves for every team a change concerns.
- Reports are numbered and kept track of one by one, but the copies the teams keep along the way are not.
- Every team that owns a step must approve. There is no majority vote, and nothing is approved automatically.
- The rule a fix can give is one column and one value, such as `refund = true`. Richer rules, taken from a step's own contract, would follow.
- A row that nothing explains would stop a fix, but the demo doesn't show that happening.

## Where it leads

There are two more stories about the same shops. In [Work you don't run](article-work-you-dont-run.md), what you expect rests on people outside: suppliers, a wholesaler and an accountant. In [One late file](article-one-late-file.md), several pipelines rest on each other, and one late file touches them all.

The third demo, [Judging the answer](../../agent/docs/article.md), takes the same moves to a pipeline whose steps are done by an AI. There, two good answers are rarely the same text, so comparing them takes judgement. The system also goes one step further: when the evidence shows the pipeline is unsafe, the governor proposes a safeguard it never had. If no step that exists can provide it, the system says what would have to be built, and a coding agent delivers it.

The fourth, [Making room](../../capacity/docs/article.md), starts from a measurement. A disk is slowly filling. The system names the night it will be full, then makes room in the cheapest way the data's owners allow.

After these come the full system, its tooling, and how others extend it. The wider argument is in [The Governor: Letting Evidence Reshape a System](../../../docs/articles/the-governor.md), and how this demo was built is in its [plan](../../../docs/history/data-pipeline-demo-plan.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude. I find it a welcome way to accelerate things.
