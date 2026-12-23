package dev.amorphic.demo.pricing;

import dev.amorphic.demo.RequestRejectedException;

/** The implementation rejected the input (bad amount, unsupported pair). Maps to HTTP 400. */
public class PricingRejectedException extends RequestRejectedException {
    public PricingRejectedException(String message) {
        super(message);
    }
}
