# pricing-calc in Java

The job the pricing demo moves: `pricing-calc-core` is the calculation, `pricing-calc-service` the service around it.

## Versions and tags

- Monorepo tags carry a prefix: `pricing-calc-java/v1.0` (HALF_UP bug) and `pricing-calc-java/v1.1` (HALF_EVEN fix plus `RoundingRegressionTest` from the caught mismatch).
- `./demo` builds Java images from these tags (the core only; the service shell comes from HEAD, so commit before testing a shell change).
- Keep `PricingCalcCore.VERSION` and the Gradle `version` in step.
- Versions name the behaviour, so Python and Java share them: Python 1.0, Java 1.0 (the bug, withdrawn), Java 1.1 (the fix), 1.2 planned in the workshop.
- The old tags `pricing-calc-java/v2.0` and `v2.1` stay for the Governor article (tag `mlp/102`); nothing current uses them.

## Golden vectors

- Golden vectors live at `amorphic-demo-env/golden/vectors.json`.
- Java tests get the path from the `golden.vectors` system property (`GoldenVectors` in core's test fixtures); Python tests get it from the `golden_vectors_path` fixture.
- The golden set deliberately has no even-digit half-penny cases before Java 1.1.

## The service

- Java speaks the envelope natively (`InvokeController`); Python is unchanged, behind the adapter.
