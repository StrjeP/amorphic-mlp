# Reshaping the Pipeline: What the Data Pipeline Demo Shows

![Five demos, each building on the others](images/pipeline/series.svg)

Amorphic systems are built to change shape safely. The first demo, [Moving the work](what-this-demo-shows.md), is the foundation: a pricing capability moves from a Python service to a Java service and then into the app that calls it, and each move is proved correct on live traffic before it serves anyone. A person designs each of those moves, and the evidence earns it. At the end, the planner finds one cheaper recipe, three steps inside a single app.

**This demo gives the planner a whole pipeline, owned by four teams.** Putting the pieces together becomes the system's job. The shape is machine-generated from the contracts of the work available, it is adopted through evidence gathered night by night, and it is earned from the people who own the work it changes.

The capabilities it shows:

- **Contracts on every step.** Each step says what it needs and what it makes true, so the system can say which steps add nothing, and which team made each fact true first.
- **A devised shape.** The planner finds a cheaper path across four teams' work, fusing three teams' steps into one pass over the data (2 passes and 1 staged copy, against 8 and 3).
- **Adopted through evidence.** The new shape runs in shadow beside the old one, judged every night against an expectation with deadlines, and goes live by moving the report's name: nothing is rebuilt.
- **Earned from people.** Every team whose work changes approves, and the system waits one more good night before it publishes.
- **A safe retreat.** The old shape is held as the fallback, cycle by cycle (daily, Sundays, month end, quarter end), before it is retired.
- **Changes meant to differ.** A fix says where its output will differ, each differing row is explained, signed off or flagged, the history is corrected, and the rows become regression cases.

To see it, run `./pipeline-demo tour` from the top of the repository (about five minutes; Java 21, jq and python3). The [step-by-step guide](../pipeline-guide.md) walks the same story by hand, with every output captured from a fresh clone. The nights are simulated and the data is invented, but every figure below is what the demo prints.

![The same report: eight passes and three copies, or two and one](images/pipeline/cover.svg)

## You have just taken charge

Every night four teams turn the day's orders from six shops into the board's daily sales report. Intake lands the shops' files, Cleaning removes duplicate orders, Enrichment adds each customer's region, and Reporting sums sales by region. The report is right, and it is costly.

Each team checks the data it is handed before trusting it, and keeps its own staged copy so it can rerun its part alone. Each team is being sensible with what it can see, and nobody can see the whole. To borrow from Melvin Conway, the pipeline has the shape of the organisation that built it. Nobody made a mistake.

You want three things: the pipeline cheaper to run, the board's report never wrong, shown by evidence night by night, and every change agreed by the teams whose work it touches.

## Act 1 · Seeing the whole

### Panel 1 · The pipeline as it is

![The pipeline as it is: four teams, nine steps, three staged copies](images/pipeline/as-it-is.svg)

On the first night the report covers five regions from 2,125 orders, of which 60 were duplicates. Every step but the customer list reads the whole night's orders, and three of them stage a copy on the way: eight passes and three copies for one report. The report carries every quality fact measured on the way to it, so it is plain that three teams checked the orders were complete and three checked for duplicates.

### Panel 2 · Which checks add nothing

![Four checks add nothing: each confirms what an earlier step already made true](images/pipeline/checks-add-nothing.svg)

Every step has a contract in the catalogue: what it needs, and what it makes true. A check passes the data through and finds something true of it; a transform makes new data. The system replays the published pipeline against those contracts and names the four checks that confirm what an earlier step already made true, with the team and step that first made it so. Nobody had to know this, and nobody had to read anyone else's code.

### Panel 3 · A shorter path, devised

![A shorter path, devised: one pass across three teams' lines](images/pipeline/planned.svg)

The planner is given the goal, the night's report, and works from the contracts and each step's catalogued cost, weighed by passes and then copies. It leaves out the checks that add nothing. It then sees that Cleaning's duplicate removal, Enrichment's join and Reporting's sum each work a row at a time, one after another in the same app, so it fuses them into one bundled step: the orders are read once and nothing is staged between them. Two passes and one copy instead of eight and three.

The bundle crosses three teams' lines, so no team could have drawn it alone, and nobody did. It is addressed by a hash of what it is, and its contract is derived from its parts.

## Act 2 · Earning the change

### Panel 4 · Proved in shadow

![Proved in shadow: both pipelines, every night, the same orders](images/pipeline/shadow.svg)

A plan is a promise until it has run. The planner's pipeline goes into a private workshop catalogue and is widened to shadow: from then on it runs beside the published one every night, on the same orders, and delivers to the shadow name of the same location, which nothing reads. The board's report still comes from the teams' pipeline.

Its expectation is the published one's (complete, deduplicated, due by 06:00, given up at 07:00) plus a report matching live's seven nights in a row. Each night the two reports have the same hash and carry the same quality facts. On the 11th a till left the amount off three orders, Intake's check stopped the run, and nothing was delivered that night by either pipeline: the board had no report, and nothing wrong reached it.

### Panel 5 · Every team agrees, and the name moves

![Every team agrees, one more night, and the name moves](images/pipeline/publish.svg)

The trial met its expectation, so its happy path is to propose publishing it. The new pipeline replaces steps owned by all four teams, so the proposal waits for each of them, and each approval is recorded with the evidence that team saw.

With all four in, publishing still waits for one more night that meets the expectation. On the 13th the planner's run starts late, and by 07:00 there is still no report from it. The breach is found by the absence of a report. The wait stops, the approvals are marked as given on earlier evidence, and the board's report, delivered on time by the teams' pipeline, is untouched. The teams approve again, and the 14th ends the wait.

Publishing moves the report's live name to the data the planner's pipeline had already built and the governor had already compared. Nothing is recomputed, so what went live is exactly what was proved.

### Panel 6 · The fallback, held per cycle

![The old pipeline held as the fallback, cycle by cycle, then let go](images/pipeline/fallback.svg)

The teams' pipeline keeps running, now delivering to shadow and still compared, and falling back would be the same move as publishing, in reverse. It is held per cycle, because a pipeline that has run clean for a week of ordinary nights has not yet met a Sunday, a month end or a quarter end. Each cycle lets it go once enough of its own occasions have run clean without it, and on nights no cycle still needs it, the fallback does not run at all. The counts are shortened for the demo.

### Panel 7 · Retired

![Retired: the old pipeline, and the staging nothing uses any more](images/pipeline/retired.svg)

Once every cycle has let it go, the governor proposes retiring the old pipeline to its owners, all four teams. Then it looks at the staging: a staging location is retired once no recipe still running writes or reads it, and its owning team approves. Cleaning's and Enrichment's staging go. Intake's stays, because the planner's path still lands the orders there.

## Act 3 · When the answer is meant to change

### Panel 8 · A fix that differs on purpose

![A fix meant to differ: each changed row explained, signed off, or not](images/pipeline/differs.svg)

In January the tills start sending refunds in the same files as sales. Every check passes, since a refund looks like any other order, and then Reporting finds its sum counts a refund as a sale. Its fix is meant to change the report, so matching the old report is the wrong test.

The fix says where it differs instead: sales differ where `refund = true`. Each night its report is compared with live's, and each differing row is sorted. A row the rule accounts for is expected. A row the fix says may differ, where the rule does not account for the change, waits for a person to sign it off. A row that differs anywhere the fix does not say it would is unexplained, and that is the unhappy path. On the 12th one shop's old till wrote `yes` for a refund, leaving 312.60 in Scotland that the rule does not explain. The night is held until Reporting, the report's owner, checks the figure (twice the refunds the old till wrote as `yes`) and signs it off.

### The history, corrected

![History corrected by moving names: nothing built twice](images/pipeline/corrected.svg)

The fix was proved over three nights, but the reports before it still counted refunds as sales. The serving recipe replays the earlier nights into shadow, and the governor proposes correcting the history by moving each night's live name to the fix's report, already compared and differing only as declared. Reporting approves. Nothing is built a second time, and every row that differed, 50 in all, becomes a regression case: a later version must make the same figures from the same nights' orders.

## What carries over, and what is new

| | Moving the work | Reshaping the pipeline |
|---|---|---|
| What changes shape | Where one capability runs | How a whole pipeline is put together |
| Who devises the new shape | A person designs the moves; the planner finds one recipe at the end | The planner, for the whole pipeline, across four teams' work |
| What proves it | Every answer compared on live traffic | Every night's report compared, against an expectation with deadlines |
| Who approves | One person | Every team whose work it changes |
| Going live | Routing changes | Moving the report's name to data already proved |
| Going back | Routing changes back | The fallback, held per cycle until each cycle lets it go |
| When the answer should change | Not covered | The fix declares where it differs, rows are signed off, history is corrected |

The moves are the same moves: shadow, trial, publish, fall back, retire, each proposed by the governor from the evidence and approved by people. What is new is how much of the shape the planner draws, and whose work it crosses. The planner proposes it, and the evidence and the teams decide whether it is earned.

## What it does not show yet

The demo keeps some things simple, and they are worth saying plainly:

- The nights are simulated and the data is invented, so the timings are illustrative.
- The staged copies are not yet inventory items in their own right, and quality facts do not yet name the data they were measured on by its inventory id.
- Approval is by every owner, with no quorum and nothing approved automatically.
- The rule a fix declares is one field and one value. Richer rules, read from the step's own contract, would follow.
- An unexplained row stops a trial, but the demo does not walk that path end to end.

## Where it leads

This demo now has a second act, [Work you don't run](work-you-dont-run.md), where what is expected rests on suppliers, a wholesaler and an accountant, and a third, [One late file](one-late-file.md), where the pipelines rest on each other.

The third demo, [Judging the answer](judging-the-answer.md), is still being built. It takes the same moves to a pipeline whose steps are prompts on language models. There two good answers are rarely the same text, so the comparison becomes a judgement, and the system goes one step further: when the evidence shows the shape is unsafe, the governor proposes a new safeguard the pipeline never had, and where nothing in the catalogue can meet it, the system says what would have to be built, and a coding agent delivers it. Its plan is [docs/history/agent-pipeline-demo-plan.md](../history/agent-pipeline-demo-plan.md).

The fourth, [Making room](making-room.md), starts from a measurement. A disk is slowly filling, and the system names the night it will be full, then makes room with the cheapest thing the data's owners allow.

After these come the full system, its tooling, and how others extend it. The wider argument is in [The Governor: Letting Evidence Reshape a System](the-governor.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude. I find it a welcome way to accelerate things.
