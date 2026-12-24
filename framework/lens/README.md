# lens: only what the job needs

Ana is in hospital. Her doctor needs to know her blood group. The garage mending her car needs its registration. Neither needs what the other sees, and neither needs everything.

A **lens** is how one thing is seen by somebody, for one purpose. It shows what that purpose needs, and nothing else. Ana is invented, but anything with an address could be seen in the same way: a service, a dataset, a machine.

## Seven looks at Ana

Each line is who is looking, what they are doing, and what they see:

```text
Dr Shah        treat            age 34, blood-group O, rhesus-factor negative, allergic-to penicillin
Joe            check-awake      call-them Ana
Joe            give-medicine    call-them Ana, allergic-to penicillin
Bridge Garage  mend-car         registration AB12 CDE, colour green
Tom            keep-in-touch    called Ana, born-in Porto
Tom            advise-on-money  age 34, savings 8200, owes 0
Tom            treat            nothing: there is no lens for this
```

- **What you see depends on what you are doing.** Joe is a nurse. To check that Ana is awake, he needs only her name. To give her medicine, he needs her allergies too.
- **One person can be two things.** Tom is her nephew and her financial adviser. At a family party he isn't there as her adviser.
- **No lens means no view.** Tom isn't her doctor. He is told only that there is no lens, in the same words as a stranger would be.

Nobody picks a lens. It follows from what they are to Ana, which is recorded with her, and from what they say they are doing.

## What a lens looks like

It is a page of rules that a person can read, with no program in it. This is Joe's, for giving medicine:

```yaml
entry: pkg:lens/give-medicine@1.0
about: { description: What a nurse needs to give somebody their medicine }
owner: { name: ward records }
for: { relationship: ward-nurse, purpose: give-medicine }
reads: [name, allergies]
shows:
  patient:
    schema: pkg:schema/medicine-check@1.0
    details:
      call-them: { copy: name.known-as }
      allergic-to: { copy: allergies.list }
    needs: [call-them, allergic-to]
leaves-out:
  name.family: the first name is enough here
```

There are only two rules so far. `copy` shows a detail as it is recorded, and `years-since` turns a date into an age. A lens that isn't honest about what it leaves out is refused when it is read.

## Nothing written down isn't "none"

If nobody has asked Ana about allergies, Joe has to know that:

```text
allergies not written down:   call-them Ana, allergic-to not recorded
asked, and there are none:    call-them Ana, allergic-to none
```

## Before it can be used

Two people have to agree: the lens's owner, and whoever speaks for the thing being looked at. Here that is Ana herself:

```text
Priya, for ward records:   agreed, and still waiting for Ana
Ana, for herself:          agreed, so it can be used
```

They are asked only once the lens has passed two tests:

- **It shows enough.** For Ana, the nurse needs to see this.
- **It shows no more.** Two people who differ only in something left out must look exactly the same.

**Once can be enough for many.** If one person speaks for a whole group of things, such as every program on a computer, a lens is agreed for all of them together, whichever there are on the day.

Either of them can take it back. If a word of the lens changes, both are asked again.

**Every look is recorded:** who, at what, and for what purpose, but not what they saw. If a look can't be recorded, nothing is shown.

## What it can't do

It believes what it is told. Somebody could give another person's name, or say that they are giving medicine when they aren't. The record means that they can be asked about it later.

## Where to look

| | |
|---|---|
| `Lens`, `Rule` | A lens, and the two rules |
| `Item` | Everything recorded about one thing |
| `Evidence` | The two tests |
| `Lenses` | Agreeing to a lens, taking it back, and looking |
| `View`, `Detail` | What is seen, or that nothing is |
| [`ReadmeTest`](src/test/java/dev/amorphic/lens/ReadmeTest.java) | The examples above, checked each time the tests run |

- **See it working:** [`docker-reader`](../docker-reader/README.md) looks at Docker through two lenses, which leaves the passwords behind. No demo uses one yet
- **The rules in full:** [spec 08](../../docs/specs/08-lenses.md)
