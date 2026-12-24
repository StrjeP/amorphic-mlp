# lens: one item, seen for one purpose

Spec: `docs/specs/08-lenses.md`. This is its first step (24 December 2026): one item with several aspects, no joining. `:docker-reader` is its first use; no demo has one yet. The next would be the pricing app's own catalogue entry.

- `:lens` (`framework/lens`), plain Java. `Lenses` is the only way in: `agree`, `takeBack`, `look`. `Item`, which holds everything, never comes out of it, and prints as its address only.
- **The lens isn't chosen by the caller.** It follows from the viewer's relationships (the item's `relationships` aspect, a list of `{who, is}`) and the purpose. The newest agreed version is used. If two different lenses fit, nothing is seen: they are never put together.
- `Lens.parse` is strict, and refuses a lens whose `reads`, `shows` and `leaves-out` don't agree. A date shown only as an age has to be in `leaves-out`.
- `Rule` is the whole list: `copy` and `years-since`. `copy` refuses a group of details, since one added to the group later would be shown without anybody agreeing. Add a rule only when a lens needs one.
- `Evidence.faults` has three checks: the examples (enough), the pairs (no more), and `unsaid` (anything recorded in an aspect that is read must be used or left out by name). It works everything out for its own day, so an age doesn't break it later.
- An agreement is a `Proposal` in `:approval`, for one lens over one item, by the lens's owner and the item's speaker. They must be two people (`by`), which `Approvals` itself doesn't check. Its id holds the lens's fingerprint, so an edited lens needs agreeing to again.
- **A group** (`Item.Group`, an address and a speaker) is agreed to once, for whatever comes to be in it: `agreeForAll`, `takeBackForAll`, `lookAtEach` (one line in the record, with how many came to what). `agree` refuses one of a group, since it would be agreed for all of them unasked. An item's speaker has to be its group's.
- A refusal is always `View.Nothing.NO_LENS`, so it can't be used to find out what exists. The reason is only in the record (`Looked`), which holds nothing that was seen.
- **A look that can't be recorded shows nothing.** The Concierge does the opposite, and answers with a warning.
- Names and purposes are believed. Nothing here checks who somebody is.
- `Ana` in the tests has her, her six lenses and their evidence (`src/test/resources/ana`). The framework's other examples are a kitchen; this one is a person because the spec's is.
