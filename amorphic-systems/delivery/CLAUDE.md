# delivery: which dataset is where

What a delivery must be is `../expectation`.

- `:delivery` (`amorphic-systems/delivery`) has `Dataset` (an inventory item: `pkg:dataset/<name>?id=<cycle>.<n>`, realises, stored, SHA-256 hash), `Delivery` (location, environment `live`/`shadow`, cycle, dataset, recipe, run, time, quality) and `DeliveryLog` (append-only JSON lines; `of(location, env, cycle)` is a cycle's latest delivery, `shows(location, env)` the latest of the cycle first delivered to the location most recently, so correcting an earlier cycle doesn't move what the name shows)
  - tests are a bakery.
