package dev.amorphic.access;

import java.util.Map;

/**
 * How a module is started, so that it can be picked up and used in any program (spec 05, section 51). A module written in
 * Java has one class that does this, and its catalogue entry names it in {@code starts}.
 */
@FunctionalInterface
public interface Starter {

    /**
     * The module, ready to answer.
     *
     * @param settings what its catalogue entry says that it must be given, by name
     */
    Handler start(Map<String, String> settings);
}
