# The Inventory Follows Deployments: Plan

**Status: finished, 23 December 2026.** All five steps are built. This is the first part of [spec 07](../specs/07-the-concierge.md), and it is useful without the rest.

## Intention

The inventory says what is running. When this was agreed, it could be wrong in two ways:

1. **It counts a version that isn't there.** If the address table says that Java 1.1 is at an address, and Java 1.0 answers there, the inventory reports a problem but still counts 1.1 as available. The planner may then plan with it.
2. **It misses a version that is there.** It looks only where the table points. A version that has left the table is not seen, even if it is still running.

Afterwards, the inventory counts what has answered as itself, wherever the catalogue says it can be reached. It also knows whether a deployment is still under way or has failed.

## What happened before

Read from the code, 23 December 2026, before step 3:

- **Only the pricing demo uses this inventory.** The other four have their own, so they aren't affected.
- **The demo's script already waits for a deployment.** It starts a service, waits up to 60 seconds for it to answer and 30 for it to say who it is, and only then changes the table. If time runs out, it stops with a message, and nothing is recorded.
- **So the table is briefly behind.** Going from step 1 to step 1b, Java 1.1 replaces 1.0 at the same address while the table still says 1.0.
- **The app refuses a table whose address answers as something else.** It checks when a table is applied, and not again until the next one.
- **The inventory looks only when it is asked, and keeps nothing.** That was a deliberate choice, and this plan changes it.

## The steps

Each is a pull request of its own. The first three change only the framework.

| | Step | Done when |
|---|---|---|
| 1 | **The states and their record.** A binding is expected, confirmed, lost, failed or ended, read from a record that only grows. How long it may take is an expectation | A kitchen's oven is replaced in a test, and each line of the table in spec 07, section 5, comes out as written. **Done, 23 December 2026:** `Bindings`, in the inventory. Nothing uses it yet |
| 2 | **The templates.** Two, built into the catalogue: a service in a container, and a module in the app. The new action `try-again`, with a limit | The same loss is handled in two ways, by two templates. **Done, 23 December 2026:** the inventory's `Templates` reads them. Nothing uses them yet |
| 3 | **The inventory uses them.** Only a confirmed version counts as available, and it looks wherever the catalogue says a version can be reached | Both mistakes above have a test that fails today. **Done, 23 December 2026:** `ObservedInventory` keeps the record, and the pricing app looks every five seconds |
| 4 | **The pricing demo.** Its script tells the inventory when a deployment starts and when a service is stopped on purpose, and `./pricing-demo inventory` shows the states | Putting Java 1.0 back by hand shows 1.1 as not there, and `plan` doesn't use it. Python, switched off at step 3b, shows as ended. **Done, 23 December 2026** |
| 5 | **Trying again.** When a deployment fails, the script does what the template says | A service that fails to start once is started again, and the record shows both attempts. **Done, 23 December 2026:** the script waits for as long as the template says, and has a limit of its own only before the app is up |

## What changes for a reader

- **The tour stays the same.** It never shows the inventory's output.
- **The guide and `DETAILS.md` quote that output,** so those blocks are captured again in step 4. A few older runs, marked with their date, stay as they were. `DETAILS.md` also said that the inventory "keeps nothing between asks", which step 3 corrected.
- **The plans shown should stay the same.** The one in the tour is made at step 4, when both pricing services have been stopped, so there is no old version to find. Step 3 checks this.
- **The catalogue's change numbers should stay the same.** The guide quotes them ("change 38"). Templates built into the catalogue come before its own log, so they don't add to the count. Step 2 checked this.

## Things to watch

- **The record must be reachable wherever the inventory runs.** It can run inside the app or as a service of its own, and `./pricing-demo tooling` moves it. Since step 4 both use the same record. Only the one in use looks and writes, and it reads the record again whenever the other has added to it.
- **What runs inside the app isn't followed yet.** There is nobody separate to ask, so it is there whenever the table says so. The template for a module in the app therefore has no use so far.
- **Looking in more places takes longer.** Most of the time nothing answers at the extra addresses. They are asked at the same time as the rest, within the same limit.
- **One address may be listed for several versions.** Java 1.0 and 1.1 share one. The answer to "who are you?" decides which of them is confirmed.
- **The newcomer test was best done before step 4,** which changed what the guide shows for the inventory. The user chose to go on. The tour is unchanged.

## Decisions

23 December 2026, with the user:

- **The inventory looks every five seconds, as well as when asked.** This is for now. Later it should be told by events, and look only occasionally, to catch anything an event missed.
- **A version gets its template from where it runs,** unless its entry names another.
- **The inventory isn't ready when the wrong version answers,** so the governor waits. The evidence may be about something else.
- **When a running service is lost, a person tries again.** This is for now. During a deployment the script does it, because it is already there and waiting. Later the governor should have a strategy.

## Room for what comes later

Neither of these is built here, but the first steps mustn't make them harder.

**Events.** What was seen, and how it came to be seen, are kept apart. A look every five seconds, a reply to a call and an event all say the same thing: "this version answered here, at this time". Each goes into the record in the same way, so events can take over from looking without changing the states.

**A strategy for a loss.** A version that stops answering is not always a fault. It may be moving to a new namespace, and then losing it at the old address is part of the move. The states allow for this in two ways:

- **A binding is one version at one address.** During a move the same version has two: confirmed at the new address, and ended at the old one.
- **Something stopped on purpose is ended, not lost.** For that, the inventory has to be told beforehand. Later the governor would say so, as part of its strategy. For now the pricing demo's script does, whenever it stops a service. Without that, switching Python off at step 3b would look like a fault.

**Not in this plan:** the Concierge itself, and the command that asks for a price from Java or from Python.
