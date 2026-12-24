# making: a no becomes a proposal

Spec 09, sections 4 and 6, and `docs/parts-plan.md`, step 3. It joins four parts: `concierge` notices that nothing fits, `catalogue` has the recipes, `front` tests, and `approval` records who agreed. Nothing is started here: that is step 4.

- **`Making.ask` goes as far as the request accepts, and no further.** *single*, *running* and *known* do nothing but answer. *new* tests, and then proposes. *single* and *running* give the same answers until something made of parts can run (step 4).
- **What proposes doesn't pass it.** `Tests` is an interface of its own. `FrontTests` starts the module twice, by itself and behind the front, with the samples its owner keeps (`Questions.settings`), and never with the settings of whoever asked. It runs the module's code in this program. Anything that goes wrong is a test that didn't pass, with the reason.
- `FrontTests` is given the fronts it can start, by exact version. A recipe whose front isn't among them can't be tested, so it isn't proposed.
- **`Wanted` is one line in a file, written once the test has passed:** what was asked for, and the terms the people are shown (owner, room, time to start). Where it stands is only in the decision log. `latest()` takes the last line for each name.
- A proposal is worked out afresh from that line each time. If the terms aren't what the catalogue says now, or the recipe can't be filled any longer, it isn't proposed. Asking again tests it, records `stopped` if somebody had agreed, and writes another line under the same name, still for whoever asked first.
- **Who may agree:** `Approvers.Every` of the requestor and the module's owner, by two different people (`by`, ignoring case and spaces). `governor` can neither agree nor turn it down. If one team is both, it is one owner with both reasons, and one person is enough. Names aren't checked, as everywhere else here.
- On the last approval the filled recipe is appended to the catalogue, which has to take changes from `governor`. If that is refused, everybody has still agreed, and the next `approve` tries to write it again.
- One that is turned down stays so. A new version of the recipe or of the module is a different proposal.
- `name` gives the first free one: `larder-over-rest@1.0`, then `@1.1` for the next version of the same larder, and `kitchen-larder-over-rest` if somebody else's larder has the name.
- `Kitchen` in the tests makes a new `Making` for each question, as a program that was restarted would, so nothing may be held in memory.
