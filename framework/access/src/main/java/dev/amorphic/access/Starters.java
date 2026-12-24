package dev.amorphic.access;

import java.util.Map;

/** Finds a module's {@link Starter} by the name in its catalogue entry, and starts the module with it. */
public final class Starters {

    private Starters() {}

    /**
     * The class that starts {@code module}, or why there isn't one.
     *
     * @param module what to call it if something is wrong
     * @param build  what the module's classes are read from
     */
    public static Class<? extends Starter> find(String module, String starts, ClassLoader build) {
        Class<?> found;
        try {
            found = Class.forName(starts, true, build);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException(module + " starts with " + starts + ", which isn't in its build", e);
        }
        if (!Starter.class.isAssignableFrom(found)) {
            throw new IllegalArgumentException(starts + " isn't a " + Starter.class.getSimpleName()
                    + ", so nobody knows how to start " + module);
        }
        return found.asSubclass(Starter.class);
    }

    /** One module, ready to answer. Starting another gives another. */
    public static Handler start(Class<? extends Starter> starts, Map<String, String> settings) {
        Starter starter;
        try {
            starter = starts.getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException(starts.getName() + " can't be started: it needs a public constructor that takes"
                    + " nothing, and works", e);
        }
        return starter.start(settings);
    }
}
