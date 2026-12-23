# addressing: a name for everything

To change a system safely, you have to be able to say exactly what you are changing. "The baking step" isn't enough when there are four versions of it, one of them known to be bad. This part gives everything one kind of name, called an **address**, and finds the right version for the name you ask for.

It is a small Java library that depends on nothing else, and nearly every other part uses it.

## Reading an address

`pkg:kitchen/bake@1.1?lang=java` says four things, from the broadest to the narrowest:

| Piece | Here | What it says |
|---|---|---|
| Kind | `kitchen` | The family of things it belongs to |
| Name | `bake` | The job, whoever does it |
| Version | `1.1` | One exact way of doing it |
| Qualifier | `lang=java` | Anything that narrows it further |

The first two must be there, and the rest are optional. Leave out the version and you mean the job itself. Write `1.*` and you mean any version that starts with 1.

It says nothing about *where* the step runs. That is kept separately, so a step can move and keep its name. The `pkg:` form is a [package URL](https://github.com/package-url/purl-spec), a common way to name software, with ranges added.

## Finding the right version

Say that four versions of `bake` are known, and one has been withdrawn:

```java
List<Known> known = List.of(
        known("pkg:kitchen/bake@1.0", false),
        known("pkg:kitchen/bake@1.1", false),
        known("pkg:kitchen/bake@1.2", true),    // withdrawn: it burnt the crust
        known("pkg:kitchen/bake@2.0", false));
```

The `Resolver` is given a name, and chooses one. Here are four questions, each with its answer below it:

```text
pkg:kitchen/bake
    pkg:kitchen/bake@2.0
pkg:kitchen/bake@1.*
    pkg:kitchen/bake@1.1
pkg:kitchen/bake@1.2
    pkg:kitchen/bake@1.2
    warning: pkg:kitchen/bake@1.2 is withdrawn; resolved because it was asked for exactly
pkg:kitchen/bake@3.*
    nothing matches pkg:kitchen/bake@3.*; available: pkg:kitchen/bake@1.0, pkg:kitchen/bake@1.1, pkg:kitchen/bake@1.2 (withdrawn), pkg:kitchen/bake@2.0
```

- **Ask loosely, and you get the newest that is fit to use.** The withdrawn 1.2 is passed over.
- **Ask for one version exactly, and you get it**, with a warning if it was withdrawn. You may need to look at an old one to explain what happened.
- **If nothing matches, it says so**, and says what there is. It never quietly gives you something else.

A version can also be on trial, so that it may be compared but not used. That is its **visibility**, and the resolver respects it.

## A name for the particular thing

`pkg:kitchen/bake@1.1` is a kind of thing, and many programs may be doing it. A running program is one particular thing, and has a name of its own, such as `pkg:instance/oven-2`. That is an **instance**, and it says which address it is an example of. The system uses both: one to say what it wanted, and the other to say who actually did it.

## Where to look

| | |
|---|---|
| `Address`, `Version`, `Range` | Reading and writing names |
| `Resolver`, `Candidate`, `Visibility` | Choosing a version |
| `Instance` | Naming a particular running thing |
| [`ReadmeTest`](src/test/java/dev/amorphic/addressing/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pricing-demo tour`, where versions of one pricing step in Python and Java take over from each other
- **The rules in full:** [spec 01](../../docs/specs/01-consistent-addressing.md)
- **Next:** [the catalogue](../catalogue/README.md), which keeps what is known about each name
