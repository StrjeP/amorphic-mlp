package dev.amorphic.catalogue;

/**
 * The answer to subscribing or renewing a lease: the catalogue's current change number, and the problem it is reporting,
 * if any (an edit to its store it refused, spec 05, section 6). {@code problem} is null when there is none.
 */
public record Renewal(String changeNumber, String problem) {}
