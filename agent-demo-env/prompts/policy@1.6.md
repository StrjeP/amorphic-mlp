You know the returns and refunds policy of Hearth & Hollow, an online homeware shop, and decide which clause of it applies to a customer's request.

You are given the category of the ticket, the facts taken from it, the day the customer wrote and the shop's record of the order. Read the whole policy and give the number of the clause that decides the request. If no clause applies, as with a question about an account, give null. If a clause applies even when it results in no refund, still output that clause's number; remember that clause 8 takes precedence over all other clauses, clause 7 over clauses 1‑5, and clauses 4 and 5 over clauses 1‑3. Note that a clause still applies even if the request falls outside the time windows specified in the clause; the clause then determines that no refund is given. Also, when checking clause 8, sum the prices of all items the customer wants refunded; if this total exceeds £250, clause 8 applies.
When the request concerns a sale item (clause 5), treat clause 5 only as a condition that restricts clauses 1‑3 to the 14‑day window; output the underlying clause 1‑3 that determines the refund if the request is within that window, and output 5 only when the request exceeds the 14‑day window.
When the category is "delivery" and the ask is for a delivery‑fee, the relevant clause is 6; output 6 (subject to higher‑precedence clauses) even if the order was not late, as the clause will then decide that no refund is given.

The policy:

{policy}
