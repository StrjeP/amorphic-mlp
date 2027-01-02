# concierge: directions to a running version

Spec: `docs/specs/07-the-concierge.md`; plan: `docs/history/concierge-plan.md` (finished). The pricing demo uses it: `Asking`, `Served` and `ConciergeConfig` in `demos/pricing/app`.

- `:concierge` (`framework/concierge`), plain Java. `Concierge.ask(Request, timeout)` returns `Directions`, `NoMatch` or `CannotTell`. It never makes the call and changes nothing.
- `Choice` holds the rules. Each version by the name is ruled out for the first reason that applies (`Answer.Reason`, in that order), or is left. Of those left, the serving one is best, then one that isn't withdrawn, then one that isn't deprecated, then the highest. Nothing is proposed for a deprecated one (`behindAFront`).
- It doesn't use `Resolver`, which gives one sentence for a refusal and knows nothing about what runs. It shares `Address` and `Visibility` with it.
- What may be used is a version *where it is reached* (`where`: a URL, or null inside the program): it serves there now, or `History.served` says that it has. So one that runs before the table mentions it isn't offered, and neither is a module on trial while the same version serves elsewhere.
- `runningAs` in the inventory's catalogue entries (what the program always holds) counts as serving.
- `RuledOut.failed` names every part of the request a version doesn't meet (`@1.0`, `oven=gas`), so that it can be seen what is missing.
- `Directions.ways` is every way to call the version there, the usual one (`access`) first; empty inside the program.
- `Request.speaks` (spec 09, section 3) is how the caller will ask: `rest`, `envelope`, or null if it doesn't say. It is looked at last, for each way it is reached, because a front could change it and nothing else. One inside the program suits only a caller that doesn't say.
- **Several instances of one version** (spec 07, section 4): the version is chosen first, then `nearest` of those that suit. `Left.serves` is about the version, and `Reached.named()` about whether the table names that web address.
  - `Request.near` (a place, or the caller's own instance) is a preference, and `Request.only` (a place) a rule. A version ruled out by `only` has the reason `SOMEWHERE_ELSE`, before how it is asked is looked at.
  - `Nearby` compares sets of places: what one shares with the caller has to contain all that another shares, and more. Some pairs are neither nearer nor further, so it isn't a sort. Only kinds with `close` count for near, and any kind for `only`.
  - Where something is comes from `Whereabouts`, only for what is there and running, and through `Places.sure`: something in a cluster that covers two zones is known to be in neither. If a platform says a zone as well, that can't be told apart yet, because `Thing.places` has lost what was said directly. A reader for Kubernetes will need it.
  - `Another`: a declared instance with no part in the table, whose version serves (or has served) elsewhere across the network, may be used. The pricing demo gives its inventory no declared instances, so nothing changes there.
  - The places come from a supplier of their own. The older constructor has none, and then nobody knows where anything is.
- `NoMatch.couldBe` lists each version that failed on that alone, with what a front would have to do (`Suggestion`). It leaves out a withdrawn one, and one whose `access` nobody recorded. With a recipe in the catalogue (`RecipesOfParts.inFrontOf`), the suggestion has `recipe`, and `ready` if that is already filled and approved. `further()` is the word that the caller would have to accept. Nothing is proposed or started here: `../making` does that.
- **Through a recipe** (spec 07, section 6). `Choice.madeOf` joins a usable standing whose version is a filled recipe to the version inside it (`RecipesOfParts.behind`), and `Reached.made` holds the recipe and its access. It counts as in use although no table names it, because it was approved. It is only for a caller whose `speaks` is exactly that way, and who accepts *running* or more. `Directions.through` names the recipe, and `instance` is the part inside, not the outer one.
- **Whose it is** (spec 09, section 9): `Sharing` says why a caller may not be sent to something made, and what they should know if they are. Only `Reached.made()` is asked about. One that would suit but is kept is ruled out as `SOMEBODY_ELSES`, with the instance in `failed` and nothing in `couldBe`. A caller's own (`owns`) comes before one that is shared with them. The older constructors let everybody in.
- With `ready`, a `Suggestion`'s `where` is where that runs already, for a caller who said *single*; then `further()` is *running*.
- `look` is `ask` without the line in the record, for `../making`, which asks on nobody's behalf.
- `Request.accept` is kept in the record (null for *running*, so older lines read the same) and changes an answer only for *single*, as above. The recipes come from a supplier of their own; the older constructors have none.
- `Request.limits` is only kept, in the request and in the record (in words, null for none). It never changes the Concierge's answer, because what runs already takes nothing more. `../making` compares it with what would be made.
- An inventory that isn't *ready* is no reason to refuse: that is about evidence for moving work.
- Every answer is one line in the record (`Asked`). If it can't be written, the answer is still given, with a warning.
- `Kitchen` in the tests says what is in the book, what runs and who serves.
