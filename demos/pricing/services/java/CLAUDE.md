# pricing-calc in Java

The job the pricing demo moves: `pricing-calc-core` is the calculation, `pricing-calc-service` the service around it.

## Versions and tags

- Monorepo tags carry a prefix: `pricing-calc-java/v1.0` (HALF_UP bug) and `pricing-calc-java/v1.1` (HALF_EVEN fix plus `RoundingRegressionTest` from the caught mismatch).
- `./demo` builds Java images from these tags (the core only; the service shell comes from HEAD, so commit before testing a shell change).
- Keep `PricingCalcCore.VERSION` and the Gradle `version` in step.
- Versions name the behaviour, so Python and Java share them: Python 1.0, Java 1.0 (the bug, withdrawn), Java 1.1 (the fix), 1.2 planned in the workshop.
- The old tags `pricing-calc-java/v2.0` and `v2.1` stay for the Governor article (tag `mlp/102`); nothing current uses them.

## The test cases

- They are at `demos/pricing/run/cases/`, a file for each version of the specification. The running system sends them to each build too (`demos/pricing/app/CLAUDE.md`).
- The builds' own tests use the newest version's. Java's get the path from the `pricing.cases` system property (`GoldenVectors` in core's test fixtures), and Python's from the `cases_path` fixture.
- Version 1.0's deliberately have no half penny after an even digit, which is how the gap went unnoticed.

## The service

- Java speaks the envelope natively (`InvokeController`); Python is unchanged, behind the adapter.
