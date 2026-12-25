# making: a no becomes something that runs

Spec 09, sections 4 and 6; plan: `docs/history/parts-plan.md` (finished). It joins five parts: `concierge` notices that nothing fits, `catalogue` has the recipes, `front` tests and is what runs, `approval` records who agreed, and the inventory follows what was started. `Making` starts nothing. `Running` does, and only a person's command (`Main`) uses its `start` and `stop`. `Programs` is how both it and a test run a front as a program.

- **`Making.ask` goes as far as the request accepts, and no further.** *single*, *running* and *known* do nothing but answer. *new* tests, and then proposes.
- **What proposes doesn't pass it.** `Tests` is an interface of its own. `FrontTests` starts the module twice, by itself and behind the front, with the samples its owner keeps (`Questions.settings`), and never with the settings of whoever asked. It runs the module's code in this program. Anything that goes wrong is a test that didn't pass, with the reason.
- `FrontTests` is given the fronts it can start, by exact version. A recipe whose front isn't among them can't be tested, so it isn't proposed.
- **`Wanted` is one line in a file, written once the test has passed:** what was asked for, and the terms the people are shown (owner, room, time to start). Where it stands is only in the decision log. `latest()` takes the last line for each name.
- A proposal is worked out afresh from that line each time. If the terms aren't what the catalogue says now, or the recipe can't be filled any longer, it isn't proposed. Asking again tests it, records `stopped` if somebody had agreed, and writes another line under the same name, still for whoever asked first.
- **Who may agree:** `Approvers.Every` of the requestor and the module's owner, by two different people (`by`, ignoring case and spaces). `governor` can neither agree nor turn it down. If one team is both, it is one owner with both reasons, and one person is enough. Names aren't checked, as everywhere else here.
- On the last approval the filled recipe is appended to the catalogue, which has to take changes from `governor`. If that is refused, everybody has still agreed, and the next `approve` tries to write it again.
- One that is turned down stays so. A new version of the recipe or of the module is a different proposal.
- `name` gives the first free one: `larder-over-rest@1.0`, then `@1.1` for the next version of the same larder, and `kitchen-larder-over-rest` if somebody else's larder has the name.
- `Kitchen` in the tests makes a new `Making` for each question, as a program that was restarted would, so nothing may be held in memory.

**Whose it is, and who else uses it** (`Owners`, `Shares`, `Share`; spec 09, section 9)

- `Shares` reads, `Owners` changes. `Shares` is the Concierge's `Sharing`, so a caller who may not use something is never sent there, nor recorded as sent. Only what is in `made.jsonl` belongs to anybody.
- `shared.jsonl` has the lines (`Share`). The last of asked, shared, refused or left says where a team stands. A refusal counts only while whoever gave it is still the owner.
- Each proposal here is for one team, and one approval settles it, by somebody other than the person who asked. It is worked out from `shared.jsonl` each time, and the decision log only keeps what was decided.
- `stop` is refused while others use it, until the day its owner named when giving it up. That day can't be brought forward while others rely on it.
- **Handing over changes two records:** `Making.handOver` writes the new owner in `wanted.jsonl`, for the recipe and for whatever would replace it, so that they may start it again. Anything agreed about a replacement that isn't approved yet is asked again. Then `made.jsonl`, which is what ends the proposal.
- `Running.start` copies the shares to whatever takes over, once that answers. One that fails to start leaves its name free, and another team may be the next to have it. So nothing is kept under that name, and one that had stopped by itself stays in the list until something has taken over.
- `Shares.own`: a team that has one from the same recipe can't ask to share another's, isn't asked to take one over, and is always sent to its own (`Sharing.owns`).

**One of its own for another team** (`Another`, in `another.jsonl`)

- `approved(recipe)` lists every team that may have one: the first, from `wanted.jsonl`, and then each with an `approved` line here. `start` allows one for each, and only replaces that team's own.
- It is proposed on *new* to a team that was refused, or if nobody is running one. A team that hasn't asked to share is told to do that first. Nothing is tested again, and nothing is written in the catalogue.
- What to have in place of an old one is approved for each team: the first by `larder-over-rest-1.1`, and the others by `another-larder-over-rest-1.1-for-chef`, once the first is approved. If the first is turned down, so is it for everybody.

**What runs** (`Running`, `Made`)

- `start(recipe, by, as, settings, port)` needs the recipe's `made` decision, and `as` to be one of the owners in `Making.approved`. An entry written by hand has none. `governor` is refused as `by`. Nothing checks names, or whoever can run the command: everybody is trusted in this version (spec 09, section 11).
- **One at a time:** `Turn` holds `made.lock` while one is started or stopped, and while a command proposes or takes an answer, across programs too. Otherwise two commands could each start one, or two people could agree without either seeing the other. A program that calls `Making` itself doesn't take a turn.
- **Order matters.** Everything that can be refused is, then the inventory is told (`Notice.STARTING`), then the program starts, then it has to answer `/meta` as itself, then it is recorded, and only then is the one it replaces stopped. One that fails on the way is ended in the inventory too.
- The program gets a cleared environment, and its settings on standard input. We write them in no record, log or message, but what the module prints goes to `logs/`, and its last line is the reason given when it doesn't start. `-Xmx` is half the agreed room: Java needs the rest, and nothing enforces the whole.
- `made.jsonl` has a line for each time one was `started`, `handed-over` or `stopped`; the last says whose it is. A process is only taken for ours if the pid has the same start time as in the record. So one that died, or a computer that was restarted, counts as not running, and `start` can be used again.
- `outOfDate` compares what runs with the catalogue; `again` tests and proposes a replacement. It can be called as often as you like: a proposal that waits isn't tested again. Neither starts anything that stays. `making propose` calls both, and could be run on a timer: it needs no name, since the system proposes, and gives 1 if something was tried and can't be proposed. Nothing runs it by itself yet.
- A newer module counts only when `Concierge.look` would send a caller to it. `Newer.waiting` is what there is but can't be used yet, and why.
- `Main` reads `making.yaml` (or `--where`): `catalogue`, `address`, `inventory` (a URL), `records` and `runs` (the files of each version, and the front's `main`). An error in a settings file never quotes the file.
- **What the command tries is what would be started:** `Programs.tried` is a `FrontTests.Layer` that runs the files named in `runs`, just as `start` does, and stops them after the test. The inventory isn't told. The module that it is compared with runs in the command itself, from its own files (`URLClassLoader`, with the command's classes first). A `Layer` in a program's own code can still use `RestFront.start` with `Setup.handler()`, as the tests do.
- `approve` and `decline` call `Making`'s own, with every rule in it, or `Owners`' if the name is one of its proposals. The command lets `governor` write in the catalogue's file, since it writes only what everybody agreed to. After an approval it shows what was agreed to: a proposal keeps its name if it is made again with other terms, so somebody may have looked at an older one. There is no command for `Making.withdraw`.
- **Limits** (`Request.limits`; `Making.over`) are compared with what the catalogue says: a filled recipe's room, and how long its template waits for it to start. What is past one isn't tested, proposed or offered to be started, and `Reply.No` says by how much. Exactly the limit is within it, and a time that nobody has recorded isn't. What would be somebody else's is compared only by the wait (`Limits.ofWaiting`), since they pay for the room. What runs already isn't compared at all.
- `ask` is `Making.ask`, with `--as` as the caller. It can't say `near` or `only` yet. Only `--accept new` takes a turn (`Turn`). It gives 1 for a no, or if it can't tell.
- `RunningTest`, `OwnersTest` and `MainTest` start real programs from the test's own classpath, and stop them after each test. The inventory in it is the real one, which asks them who they are.
