package dev.amorphic.demo;

/** The request was refused: its input was invalid, or the outcome's run was rejected. Maps to HTTP 400. */
public class RequestRejectedException extends RuntimeException {
    public RequestRejectedException(String message) {
        super(message);
    }
}
