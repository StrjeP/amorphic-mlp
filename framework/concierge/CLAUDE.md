# concierge: directions to a running version

Spec: `docs/specs/07-the-concierge.md`; plan: `docs/history/concierge-plan.md` (finished). The pricing demo uses it: `Asking`, `Served` and `ConciergeConfig` in `demos/pricing/app`.

- `:concierge` (`framework/concierge`), plain Java. `Concierge.ask(Request, timeout)` returns `Directions`, `NoMatch` or `CannotTell`. It never makes the call and changes nothing.
- `Choice` holds the rules. Each version by the name is ruled out for the first reason that applies (`Answer.Reason`, in that order), or is left. Of those left, the serving one is best, then one that isn't withdrawn, then the highest.
- It doesn't use `Resolver`, which gives one sentence for a refusal and knows nothing about what runs. It shares `Address` and `Visibility` with it.
- What may be used is a version *where it is reached* (`where`: a URL, or null inside the program): it serves there now, or `History.served` says that it has. So one that runs before the table mentions it isn't offered, and neither is a module on trial while the same version serves elsewhere.
- `runningAs` in the inventory's catalogue entries (what the program always holds) counts as serving.
- `RuledOut.failed` names every part of the request a version doesn't meet (`@1.0`, `oven=gas`), so that it can be seen what is missing.
- `Directions.ways` is every way to call the version there, the usual one (`access`) first; empty inside the program.
- `Request.speaks` (spec 09, section 3) is how the caller will ask: `rest`, `envelope`, or null if it doesn't say. It is looked at last, for each way it is reached, because a front could change it and nothing else. One inside the program suits only a caller that doesn't say.
- `NoMatch.couldBe` lists each version that failed on that alone, with what a front would have to do (`Suggestion`). It leaves out a withdrawn one, and one whose `access` nobody recorded. It is words only: nothing is proposed, built or started, and there is no *accept* yet.
- An inventory that isn't *ready* is no reason to refuse: that is about evidence for moving work.
- Every answer is one line in the record (`Asked`). If it can't be written, the answer is still given, with a warning.
- `Kitchen` in the tests says what is in the book, what runs and who serves.
