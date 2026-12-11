package dev.amorphic.composer;

/**
 * A run that couldn't be made or carried out: no recipe for the outcome, no route for a step, or a step whose binding
 * couldn't reach what it binds to. A step that answers with an error is not this: that ends the run with an error
 * reply ({@link Run#failure()}).
 */
public class CompositionException extends RuntimeException {

    public CompositionException(String message) {
        super(message);
    }

    public CompositionException(String message, Throwable cause) {
        super(message, cause);
    }
}
