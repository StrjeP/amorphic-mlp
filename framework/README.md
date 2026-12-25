# The framework

These are the parts that the five demos are built from. Together they let a system change its own shape safely: propose a new way of doing a job, prove it beside the old one, and switch only when a person agrees.

This is the code behind the articles on [Amorphic Systems](../docs/series-comparison.md): that page says how much of each idea is built here.

You don't need this page to follow a demo. It is for when you have seen one, and want to know what is underneath.

The framework knows nothing about prices, reports or support tickets. A demo brings its own steps, data and rules, and uses the parts it needs. The build fails if a part ever depends on a demo.

## How the parts fit together

Follow one change from start to finish. Say that a kitchen bakes bread, and there may be a better way to do it.

1. **Everything has a name.** `pkg:kitchen/bake@1.0` is version 1.0 of the step that bakes. Every other part uses these names. (`addressing`)
2. **Everything is called in the same way**, whether it is inside the program or across the network. So a step can move without its callers noticing. (`envelope`, `access`)
3. **The system knows what there is.** The catalogue holds what is known: each step, what it needs and what it gives back. The inventory finds out what is running now. (`catalogue`, `inventory-core`)
4. **It works out a better way.** The planner is told what is wanted, and finds the steps that get there for the least cost. That list of steps is a recipe. (`planner`)
5. **The recipe runs beside the old one**, and every run records which program answered each step. (`composer`, `topology`)
6. **It is judged.** What good looks like was written down beforehand: what must be true, and by when. (`expectation`, `delivery`, `measure`)
7. **A person decides.** The governor reads the evidence and proposes the switch. Who approved it, and what they were shown, is kept for good. (`governor-core`, `approval`, `records`)

## The parts

Start with `addressing`, `catalogue` and `planner`: the others rest on them.

**Knowing what there is**

| Part | What it does | See it in |
|---|---|---|
| [`addressing`](addressing/README.md) | Gives everything a name, and finds the right version for the name you ask for | Every demo |
| [`catalogue`](catalogue/README.md) | Remembers every step, version and recipe, including those that may no longer be used | All but Patched by Friday |
| [`inventory-core`](inventory-core/README.md) | Finds out what is running now, and what it says it is | Moving the work |
| [`concierge`](concierge/README.md) | Tells a caller which running version meets its needs, and where it is | Moving the work |
| [`lens`](lens/README.md) | Shows somebody one thing, for one purpose, with only what that purpose needs | No demo yet |
| [`docker-reader`](docker-reader/README.md) | Asks Docker what runs on a computer, and passes on only what a lens shows | No demo yet |

**Working out what to do, and doing it**

| Part | What it does | See it in |
|---|---|---|
| [`planner`](planner/README.md) | Works out the steps from what you have to what you want | Every demo |
| [`composer`](composer/README.md) | Runs a recipe, passing what each step makes to the next | All but Patched by Friday |
| [`envelope`](access/README.md) | The one shape that every request and reply has | All but Patched by Friday |
| [`access`](access/README.md) | One way to call a step, wherever it is | All but Patched by Friday |
| [`front`](front/README.md) | Lets a program that only knows REST ask one of our modules, and checks that it gets the same answers | No demo yet |

**Judging it**

| Part | What it does | See it in |
|---|---|---|
| [`topology`](topology/README.md) | Records which programs actually answered | All but Patched by Friday |
| [`expectation`](expectation/README.md) | Says what must be true and by when, and whether it was | The pipeline, Judging the answer, Making room |
| [`delivery`](delivery/README.md) | Records which data went where, and when | The pipeline, Making room |
| [`measure`](measure/README.md) | Keeps measurements, and draws a straight line through them to say when something will run out | Making room |

**Deciding**

| Part | What it does | See it in |
|---|---|---|
| [`approval`](approval/README.md) | Keeps what was proposed, who approved it and what evidence they saw | Every demo |
| [`making`](making/README.md) | When nothing running suits a caller, tests and proposes what could be made for them. Once it is approved, a person can start it, and share it with others | No demo yet |
| [`governor-core`](governor-core/README.md) | The first demo's governor: its rules for when to propose a move. The other demos have their own | Moving the work |
| [`records`](approval/README.md) | Writes these things to a file, one line each, only ever adding to the end | Every demo |

**For one kind of job**

| Part | What it does | See it in |
|---|---|---|
| [`builds`](builds/README.md) | Says what is inside a build, and keeps the record of how its code was changed | Patched by Friday |
| [`present`](present/README.md) | Answers "what would this touch?" about how things stand now. It is the one part in Python | The pipeline's second story |

Three small programs, [`catalogue-service`](catalogue-service), [`inventory-service`](inventory-service) and [`governor-service`](governor-service), run those parts as services of their own. The first demo uses them to show that the system's own tools can move, just as a step can.

## Where next

- What the words mean, and why each was chosen: [terminology](../docs/terminology.md)
- The rules each part follows, in full: [the specs](../docs/README.md#to-work-on-the-framework)
- The `CLAUDE.md` in most folders has notes for AI assistants. They are dense, and the most detailed account of the code
