package dev.amorphic.demo.pricing;

import dev.amorphic.access.Handler;
import java.util.Optional;

/** Whether the batch-convert capability can run in this build: it needs pricing-calc-core inside the app. */
public final class BatchConvert {

    private BatchConvert() {}

    /** The handler, when pricing-calc-core is in this build; empty otherwise, and then batch-convert isn't running. */
    public static Optional<Handler> ifCoreInside() {
        try {
            Class.forName(Bindings.CORE_CLASS, false, BatchConvert.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return Optional.empty();
        }
        return Optional.of(new BatchConvertHandler());
    }
}
