# builds: what is inside, and what was changed

One day a notice arrives: a library has a fault, and everything that uses it must be patched by Friday. The first question is "which of our programs is it in?", and it is harder than it sounds. A library is often there only because another library uses it.

This part answers that question. It also keeps the record of how each program was put right, so that the change can be checked afterwards.

## Which programs is it in?

A kitchen has three programs: an oven timer, a set of scales and a menu. A notice arrives about version 1.4 of `calendar`, which gets leap years wrong:

```text
pkg:service/oven-timer@1.0
    uses pkg:library/clock@3.1, which uses pkg:library/calendar@1.4
pkg:service/menu@1.0
    uses pkg:library/calendar@1.4
```

The scales aren't affected, so they aren't listed. The oven timer never asked for `calendar`, and has it all the same. The answer comes from the finished programs themselves, and not from a list that somebody has to keep up to date.

Each **build**, which is a finished program with everything packed inside it, is known by a fingerprint of its contents. So evidence about one build can't be mistaken for evidence about another.

## Changing the code once

If six programs need the same change, it is better to write the change once than six times. A **rewrite** is a change written as a rule, such as "`day()` becomes `date()`", which can be applied to any program. An AI may have written it, so it has to earn its use. This is what you are told if you try to use one at each stage of its life:

```text
written:     pkg:rewrite/calendar-upgrade@1.0 is written, and must be approved first
proved:      pkg:rewrite/calendar-upgrade@1.0 is proved, and must be approved first
approved:    used
withdrawn:   pkg:rewrite/calendar-upgrade@1.0 is withdrawn (it missed the last day of the month), and must be approved first
```

It must be **proved** on examples, and then **approved** by a named person. If it turns out to be wrong it is **withdrawn**, with the reason, and every build it was used on is on record. A withdrawn rewrite never comes back: a new version has to be written, and earn its use from the start.

This part keeps the rules and the record. Applying a rewrite to the code is the demo's job.

## Where to look

| | |
|---|---|
| `Build`, `BuildLog` | What is inside a program, and the record of every build |
| `Notice` | A library that must be replaced, and the builds that contain it |
| `Rewrite`, `Rewrites` | A change written once, and what has become of it |
| `Run`, `Gate` | Whether a new build has shown that it answers as the old one did |
| `Acceptance` | Somebody knowingly leaving a build as it is, until a date |
| [`ReadmeTest`](src/test/java/dev/amorphic/builds/ReadmeTest.java) | The examples above, checked each time the tests run |

- **See it working:** `./forced-change-demo tour`
- **Back to:** [all the parts](../README.md)
