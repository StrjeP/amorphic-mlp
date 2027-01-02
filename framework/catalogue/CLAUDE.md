# catalogue: what is known about

Spec: `docs/specs/05-catalogue.md`. It was built in passes, which some notes name. How the pricing demo uses it is in `demos/pricing/app/CLAUDE.md`.

## The store: a log of changes

- Catalogue (spec 05; pass 2: lookups; pass 3: entries made of aspects, and a log of changes; pass 4: the definition in the catalogue): `:catalogue` (`framework/catalogue`).
- The store, `catalogue.yaml`, is a log (`CatalogueLog`): `changes:`, each either `entry: <address>` setting some aspects (whole; others kept; the first change adds the entry; optional `note`) or `policy: { accept-undeclared }`.
- Changes are numbered from 1 and the catalogue's **change number** is the number of the last one (text, e.g. "28"; called its version until 11 December 2026, and still the `version` field on the wire).
- An `Entry` is an address plus named `Aspect`s (schema address plus body, like envelope aspects).
- A version needs its capability's entry first.
- The catalogue's YAML refuses duplicate keys.

## The definition is in the catalogue too

- The definition is in the catalogue (pass 4): a `Definition` entry `pkg:definition/<kind>@<version>` (one aspect, `aspects`: name to `{schema, fixed}`) says which aspects a kind may have, and each aspect's schema is a schema entry (JSON Schema, checked with networknt's validator on every change).
- The root (`CatalogueLog.ROOT`, from `src/main/resources/dev/amorphic/catalogue/root/root.yaml`, a log itself; `checkRoot` checks it describes itself) holds the aspect schemas `pkg:schema/catalogue-<aspect>@1.0` (`catalogue-capability-about`, `catalogue-outcome-about` for the two `about`s) and the definitions at 1.0: capability `about`; version `placement`, `access`, `contract` (fixed), `visibility`, `lifecycle`; outcome `about`, `recipe`, `visibility`; schema `content` (fixed; its file read in); definition `aspects` (fixed).
- Root entries come back from lookups but have no change number.
- Each change is checked against the highest definition of its kind at that point; a log may add a later definition in major 1 (it must keep every earlier aspect with the same schema and fixedness) and schemas for new aspects, so a new aspect needs no code; a new major waits for lenses.
- Only the kind-from-address rule stays in code (`Aspects.Kind`, now with `DEFINITION`). (Definitions were called models until 11 December 2026; `pkg:model/` is now free for language models, which are catalogue entries of their own: `docs/terminology.md`.)
- The root has `pkg:definition/outcome@1.2` (adds `expectation`, `delivers`) and `@1.3` (adds `lifecycle`: an outcome version can be withdrawn, `Recipe.withdrawn`, skipped by the resolver) and `@1.4` (adds `differs`, schema `catalogue-differs@1.0`) and `@1.7` (adds `asked`: who an outcome is asked of, how often, and what it is for) and `@1.8` (adds `rests`: which outcomes it rests on, for which cycles, and how long it needs) and `@1.6` (adds `wants`, clauses its result must satisfy whichever recipe gives it; the root also has the schema `catalogue-demand@1.0`, whose aspect a catalogue adds to its own version definition, as for `cost`) and a `LOCATION` kind (`pkg:location/<name>`, definition `pkg:definition/location@1.0`: `about` with owner and environments; `@1.1` adds `lifecycle`, so a location can be retired).

## Specs

- Spec 05, section 52. A `SPEC` kind: a version's address with no qualifiers, and the aspect `spec` (`description`). It is the one kind that the address can't tell by itself, since many examples have versions with no qualifiers that do run. So `Entry.kind()` is right and `Aspects.Kind.of(address)` says `VERSION` for both.
- `pkg:definition/spec@1.0` has `spec` and `contract`, both fixed. With no `placement` or `access` there, a spec can't be made runnable.
- **They are in `Capability.specs()`, never in `versions()`,** so the resolver, planner, inventory and governor don't meet them. Keep it that way.
- A version with no contract gets its spec's when the typed catalogue is made (`Catalogue.fromSpecs`), and again when two are joined. The entry itself isn't changed, so what reads raw entries has to look (`RecipesOfParts.contract`).
- **Deprecated** (spec 05, section 53): a spec's `lifecycle` (`catalogue-spec-lifecycle@1.0`, from `pkg:definition/spec@1.1`) is `deprecated: { why, use }` or `withdrawn`. `fromSpecs` passes both to each build: `Version.deprecated`, and a `withdrawn` that says so. A build's own `lifecycle` has no `deprecated`, on purpose.
  - **Cases** (spec 05, section 54): a spec's `cases` (`catalogue-cases@1.0`, from `pkg:definition/spec@1.2`, fixed) is an eval set, or `{ file: ... }`, which `CatalogueLog.cases` replaces with what is in the file. `Catalogue.knowing(met)` and `actions(met)` are the catalogue for somebody who knows which specs each running version meets (`InventorySnapshot.met`): not deprecated if it meets one that isn't, and the newest one's contract for the planner. The catalogue itself never holds what was shown.
  - `Version.deprecation()` is the one sentence that every warning uses, after the address. `RecipesOfParts` reads raw entries, so it looks at the spec itself (`specOf`).
  - `use` is checked when the whole log is folded, so it may name a spec added by a later change.
- `Entry.only` always keeps the `spec` aspect, or a cut answer would read as something that runs.

## Ways to call a version

- `access` is the usual way, and the only one that routing reads. `other-ways` (spec 05, section 49) lists the rest, each in the same form. The root has only its schema (`catalogue-other-ways@1.0`), as for `cost`.
- `Version.everyWay()` gives them all, the usual one first; `Access.speaks()` says what the caller must speak (`envelope`, `rest`).
- `other-ways` without an `access` is refused when the log is folded, not when an answer is read: an answer may hold only some aspects.
- `catalogue-other-ways-1.0.json` repeats the form of `catalogue-access-1.0.json`, since schemas here don't refer to each other. Change both together.

## Templates

- A `TEMPLATE` kind (`pkg:template/<name>`, spec 07 section 5): how long things of one technology may take to start and to come back, and what to do then. The root holds two entries of its own, `container-service` (runs remote) and `app-module` (runs local). Root entries don't count as changes.
- `Catalogue.template(version, runs)` gives the one the version's `template` aspect names, or the one for where it runs. The root has only that aspect's schema (`catalogue-template@1.0`), as for `cost`, since catalogues have version definitions of their own at 1.1.
- The listing carries templates, for the inventory. A lookup by a template's address finds nothing, as for a location.

## Places

- Spec 10, section 8, and spec 05, section 50. A `PLACE` kind: any address whose kind starts `place.`, such as `pkg:place.region/paris`. No version. Its aspects (`about`, `inside`) are in `pkg:definition/place@1.0`, the same for every kind.
- **Each kind of place has a definition of its own,** `pkg:definition/place.region@1.0`, with one aspect, `place` (`description`, `inside`: qualifier to kind, `close`). `PlaceKind` reads it, not `Definition`, so a new kind needs no code. The root has region, zone and computer; a platform's kinds come with whatever reads the platform.
- An address has exactly the qualifiers its kind's `inside` lists. Anything else a place is inside goes in the entry's own `inside: { places: [...] }`. A later version of a kind may change `close`, never `inside`.
- `Places` reads them: `around(place)`, `in(place)`, `matching(search)`, and `sure(places)`, which leaves out what something is only maybe in (a cluster in two zones). A place with no entry can be asked about too. A search with a word no kind uses is refused, since finding nothing would look like an answer. `matching` follows entries' `inside` as well as addresses.
- In YAML, an address with a `?` needs quotes inside `[ ]`.
- The listing carries them, with the kinds this catalogue adds (never the root's), and `CatalogueCopy.places()` reads them, the first catalogue read counting. Not in the typed `Catalogue` or a lookup yet.

## Recipes of parts

- Spec 05, section 51, and spec 10, section 6. A `RECIPE` kind, `pkg:recipe/<name>@<version>`, with `about`, and `needs` or `fills` (both fixed, one of them from the entry's first change, so a loop can't be written). Not to be confused with `Recipe`, the composer's, which is an outcome's recipe of steps.
- `RecipesOfParts` reads them, from entries as `Places` does: `recipe` (what one needs), `fill(recipe, with)` (the parts, the modules and the room added up, or every fault at once, in one message), `filled(address)` (the same for an entry that fills one). `CatalogueCopy.recipesOfParts()` includes the catalogues joined in.
- `front` (from `pkg:definition/recipe@1.1`) says which part goes in front of which, and how the two are asked. `inFrontOf(version, asked, caller)` finds the recipes for a caller, with the filled one if somebody approved it. It has the newest recipe first.
- `access` (from `pkg:definition/recipe@1.2`) is how what a filled recipe makes is called. `behind(recipe, caller)` gives the version inside and that access, and is empty if any part, or either recipe, is withdrawn or isn't for this caller. It and `inFrontOf` are the only places that look at a recipe's `visibility`.
- `template(recipe)` is the one it names, or the one named by the recipe it fills.
- What a new recipe names must be there and usable **when it is added** (`check(entry, added)`). A part withdrawn later doesn't stop the log being read. `filled` then refuses, with the reason.
- `module` on a version has only its schema in the root, as for `cost`. **`owner` has no schema in the root:** the pipeline and agent demos have `pkg:schema/owner@1.0` of their own, and a test uses `catalogue-owner` as a catalogue's own aspect.
- A setting's value is never in the catalogue. `FilledRecipe.check(settings)` says what is missing or unknown, and never repeats a value.
- `Room` is what is *needed*: memory in bytes, as the inventory's amounts are.
- A module's `contract` is the planner's, so it has to ensure something.
- The listing carries them; not in the typed `Catalogue` or a lookup.

## Reading it: lookups, not copies

- `Entries` reads entries as the typed `Catalogue` (capabilities, outcomes as `Recipe`s, schemas with content; definitions and aspects it doesn't know are left out, and travel in `Answer.wire()`, read with `Answer.aspect`), which every reader still works with; `Catalogue.fromTree` parses that typed shape (tests write it directly) and `Catalogue.load(path)` reads a log.
- `CatalogueCopy` is entries plus policy plus the typed view at a version; `changedAfter` names the addresses later changes set (a capability's change names its versions too).
- Readers ask, they don't copy: `Lookups` is `lookup(Lookup)` -> `Answer`, `listing()` and `policy()`.
- A `Lookup` is an address at any rung plus a caller and a use (serve, canary, shadow), or `Lookup.tooling` (sees every entry, chooses nothing), and optionally the aspects wanted (`only(...)`, `&aspects=`); matching, visibility and the choice use whole entries.
- An `Answer` carries the change number (`version`), `entries` (typed, cut to the aspects asked), `wire` (the entries, each version with its capability entry), `chosen` with `warnings`, or `noMatch`.
- The listing (capability, version, spec, outcome, template, place and recipe entries) is for the inventory, governor and planner; the policy is `accept-undeclared`.
- Wire forms (`CatalogueJson`): an entry is `{address, aspects: {name: {schema, body}}}`; answers and the listing carry entries lists.
- `CatalogueSource` (`Lookups` plus subscribe) has `FileCatalogue` (in-process over `catalogue.yaml`: checks it every second; refuses an edit that alters or removes an earlier change, sets an aspect its definition doesn't name or a body its schema refuses, sets a fixed aspect differently, edits a schema file in place, or can't be read, keeping the old version; events name what changed, 15s lease) and `RemoteCatalogue` (`GET /lookup?address=&caller=&use=` or `&tooling=true`, plus `&aspects=`, `/listing`, `/policy`, `POST /subscriptions`).
- `CatalogueCache` is a reader's cache of answers: an event marks the answers whose request matches a changed address (asked again when next wanted), a renewal at an unknown version marks all, an unreachable catalogue leaves held answers served and the cache stale (a lookup never given fails), and moving re-asks the held lookups at the new place.
- `Lookups.over(address, version, catalogue)` answers from memory (tests; ignores aspects).
- `:catalogue-service` serves a `FileCatalogue` (`/lookup`, `/listing`, `/policy`, `/subscriptions`, `/health`, `/meta`).
- Address `pkg:amorphic/catalogue@0.1?lang=java` (the old `@1.0?lang=yaml` is withdrawn, not removed).

## Several catalogues: names, links and referrals

- Pass 5: catalogues have names, `pkg:catalogue/<name>` (kind `CATALOGUE`, definition `pkg:definition/catalogue@1.0`: `about`, `link`), apart from the software serving them (`/meta` still realises `pkg:amorphic/catalogue@0.1?lang=java`; the service's `amorphic.catalogue.name`, the app's `amorphic.catalogue-name`).
- An entry for another catalogue links to it: `link: { covers: [pkg:<kind>/<name> or pkg:<kind>/*], callers }` (`Links`).
- An `Answer` (and `CatalogueCopy`) carries `referrals` (catalogue names; tooling always gets them, others when a link covers the lookup and allows the caller) and `referred` (the other catalogues' answers, joined: `Answer.joined`, `Catalogue.join`, the choice made again over everything; `sources()` names each catalogue and its version); the wire forms carry both.
- `CatalogueCache` follows referrals through `Catalogues` (finds a source by name; `Catalogues.of(map)`), never asking one twice, subscribes to each catalogue it reads from (an event from any marks the answers it touches), and answers without one it can't find or reach, with a warning; `Status.others` lists them.
- Pass 6: a link may also say `uses` (anyone is referred for those uses; `callers` for any use): the demo's link is `callers: [planner], uses: [shadow]`, so anyone may compare against the workshop and only the planner be served from it.

## Writing to it, and planned recipes

- `FileCatalogue.writers(...)` names who may `append` (a change checked by the log's rules, then written at the end and announced; `Added`/`Refused`); the published catalogue takes `governor`, the workshop `planner` and `governor`; `CatalogueSource.append` (default refuses), `RemoteCatalogue` appends through the service's `POST /changes` (`amorphic.catalogue.writers`).
- `PlannedRecipes.add(workshop, seen, outcome, input, description, problem, plan)` adds a plan's recipe as the next minor of the outcome over every version the planner sees, private to the planner, with a `plan` aspect (`pkg:schema/catalogue-plan@1.0`, root definition `pkg:definition/outcome@1.1`; `Entries` reads it into `Recipe.plan`); a plan already held is `AlreadyHeld`.

## Next, and the spec

- Next: lenses, aspects in events, routing honouring stage.
- Spec 05 is `docs/specs/05-catalogue.md`.
