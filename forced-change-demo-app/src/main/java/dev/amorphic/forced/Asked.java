package dev.amorphic.forced;

import java.lang.reflect.InvocationTargetException;
import java.util.List;

/**
 * A program of its own that asks one build one thing, so that a build which never answers can be stopped without
 * stopping the app ({@link Hole}). It may use nothing but the JDK. It says "asked" once it is about to ask, then what
 * became of it.
 */
public final class Asked {

    private Asked() {
    }

    /** args: the class that answers, then the request. */
    public static void main(String[] args) throws ReflectiveOperationException {
        var answering = Class.forName(args[0]).getMethod("answer", List.class);
        System.out.println("asked");
        try {
            System.out.println("answered: " + answering.invoke(null, List.of(args).subList(1, args.length)));
        } catch (InvocationTargetException thrown) {
            System.out.println("refused: " + thrown.getCause().getMessage());
        }
    }
}
