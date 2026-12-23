# measure: when will it run out?

It is better to know that a disk will be full next week than to find out when it is. This part keeps a measurement for each day, and works out where they are heading.

## A freezer filling up

A freezer has room for 200 loaves. We count them for five days, and ask when it will be too full:

```text
2027-03-01    100 loaves
2027-03-02    108 loaves
2027-03-03    122 loaves
2027-03-04    128 loaves
2027-03-05    140 loaves

each day:             10 more
on 9 March:           180 loaves
no room for more on:  2027-03-12
```

The forecast is a straight line through the latest measurements, and nothing cleverer. Anybody can check it with a ruler, and that matters when a person has to decide something because of it.

A straight line can't see a busy season or a sudden jump coming. But it is worked out again whenever there is a new measurement, so it puts itself right as they come in. With too few measurements to go on, it says nothing at all.

It doesn't decide what to do about a shortage. That is for whoever is using it.

## Where to look

| | |
|---|---|
| `Measurement`, `MeasurementLog` | One day's amount, and the record of them all |
| `Forecast` | The line, and the day it passes a limit |
| [`ReadmeTest`](src/test/java/dev/amorphic/measure/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./capacity-demo tour`, where a disk is filling up and room has to be made on it
- **Next:** [approval](../approval/README.md), where people decide what to do about it
