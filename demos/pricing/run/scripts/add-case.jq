# The test cases of version 1.1: those of 1.0, which it is given, and the request that a person gave the right answer to.
.address = "pkg:evals/pricing-calc@1.1"
| .description = "Every case of 1.0, and a request that two versions answered differently, with the answer that a person said is right."
| .cases += [{ id: "\($amount) \($from) to \($to)", slice: "found by comparing",
    ask: { amount: $amount, from: $from, to: $to }, answer: { amount: $right, currency: $to } }]
