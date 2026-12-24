# composer: runs a recipe

Spec: `docs/specs/04-composition.md`.

- `:composer` (`framework/composer`) has `Recipe` (an outcome `pkg:outcome/<name>@<version>` and its steps: capability, schema, `with` expressions over `input`/`item`/earlier steps, optional `each` fan-out with `pass-through`), `Router` (one `Routing` snapshot per run, which spec 04 called a plan until 11 December 2026: plan now means only what the planner devises, so plan, recipe, route, topology; a `Route` is a served `Leg` plus an optional compared one), `Composer.run(outcome, envelope) -> Run` (every step an `invoke`, each caused by the outcome request; a recipe is a graph, `Recipe.feeds()` from each step's expressions, and steps run wave by wave, `Recipe.waves()`, those of one wave side by side on virtual threads; the result is the last step's output or gathered from several, `Recipe.Result` (schema plus field expressions, the catalogue's `recipe.result`); steps naming one `bundle` (`Recipe.bundles()`, a chain) run as one pass where the router gives each a `Fusible` (`Routing.fusible`; the first part reads, each row goes through every part, the last ends the pass; each part is still recorded as a call), and one by one otherwise; quality facts travel with the data (`Quality`, the envelope's `quality` aspect, `pkg:schema/quality@1.0`: dataset, condition, held, measured, step, instance): a reply's facts are stamped with the step and the instance that answered, each request is sent the facts about the references it holds, and the outcome's reply (or error) carries every fact of the run (`Run.quality()`; a `Fusible.Part` reports its own); `completed` finishes after the comparisons with the shadow result and one recorded topology for the plan).
- Recipes live in the catalogue's `outcomes`.

## A step that needs another recipe

- Spec 04, section 11, and spec 10, section 5: a step whose `capability` is an outcome (`Step.needsRecipe()`) is answered by a run of that outcome's recipe. The catalogue's format didn't change.
- `Composer.ready` finds and routes every recipe, however far down, before a step starts: one routing snapshot, the same asker for visibility. The `Router` is never asked about such a step. Its leg has the binding `recipe`, no invoker, and the composer's own instance.
- `Run.Call.made` is the run that made the answer. It records its own topology and calls, caused by the outer request, so the outer run doesn't record that call again. `Run.calls()` counts what is inside.
- A shadow inside it, or a newer recipe for it at stage shadow (preferred), becomes the call's `compared`, so it reaches the outer shadow result. A run on trial compares nothing itself (`Ready.servedOnly`, `compare = false`).
- Facts keep their instance, and their step is named from outside: `sauce/boil`.
- `Recipe.loop` finds a recipe that needs itself. The catalogue refuses one when it is read, and `ready` checks again, since the recipes may be in different catalogues.

## A recipe compared beside the one serving

- Spec 04, section 10: `Recipes.recipe(outcome, caller, use)` (the two-argument form serves)
  - the composer asks to serve and to compare, and a different recipe for comparing runs beside the served one, once it has answered, as a run of its own (`Run.RecipeShadow`: its own request caused by the outcome request, its own topology naming its plan, its departures), on the same routing snapshot with no step comparisons
  - `Run.Completed.recipeShadow`.
