# addressing: names for everything

How anything here is named, and how a name finds a version. Spec: `docs/specs/01-consistent-addressing.md`.

- `:addressing` (`framework/addressing`), plain Java with no dependencies, built to spec 01 (`docs/specs/`, where every spec lives, moved from the author's private notes on 11 December 2026; edit them there, in the same pull request as the code they govern; `docs/terminology.md` is the draft glossary they will share).
- `Address` reads and prints the PURL form (canonical: qualifiers sorted), knows its rung (capability, range, version, implementation), narrows and broadens.
- `Version` is dotted numbers, the one scheme; `Range` is a wildcard (`2.*`, `*`).
- `Instance` names a manifestation (identity, realises, host)
  - its `address()` is `pkg:instance/<name>`, a part's `pkg:instance/<part>?host=<host>`, `Instance.name(text)` reads a name either way (plain names from before still read), parts go one level deep, and the catalogue refuses `pkg:instance/` entries
  - on the wire `pkg:schema/instance@1.1` is `{address, realises}` (1.0's `identity`/`host` still read, refs equal by address), every `/meta` answers it, `instances.yaml` may say `address:`, and `TopologyLog` keeps a shape's recorded address
  - the pricing demo declares and passes every instance by address (`instances.yaml` `address:`, `AMORPHIC_INSTANCE`), and a host named by its address names its parts `pkg:instance/<part>-<version>?host=<host>`, while plain-named hosts (the other demos) keep `<host>/<part>`
  - the agent demo declares its prompts by address too (no host: they run on a model), its recordings keep their file names, and `EvalRun.who` reads what was kept before, plain names, as the same instances (`docs/history/instance-addresses-plan.md`, all four slices; the app's catalogue entry waits).
- `Resolver` picks the highest matching version; floating requests skip withdrawn and planned versions, pinned ones resolve a withdrawn version with a warning, no match names both sides. Among those that fit, a withdrawn one comes last and a deprecated one (`Candidate.deprecation`) next to last, before version and name are compared.
- `Visibility` (stage `private`/`shadow`/`canary`/`everyone` plus callers; none said means everyone) is a third control: `Resolver.resolve(request, candidates, preference, caller, use)` (use: serve, canary, shadow) skips what that caller may not have for that use, pinned or not; the catalogue's versions and outcomes may say `visibility:`, the composer chooses a recipe by caller (`recipe(outcome, caller)`), and `PlanRecipe.of` makes recipes private to `planner`.
- Nothing compares addresses as text; wire shapes carry canonical text and parse at the edges.
- Framework tests use neutral examples (`greeter`), never pricing.
