package dev.amorphic.lens;

import java.util.List;

/** Where a detail is recorded: an aspect, and the names inside it, written {@code birth.date}. */
record Path(String text) {

    Path {
        if (text == null || !text.matches("[^.\\s]+(\\.[^.\\s]+)*")) {
            throw new IllegalArgumentException("'" + text + "' isn't a detail's place: write <aspect>.<detail>");
        }
    }

    String aspect() {
        return text.split("\\.")[0];
    }

    List<String> within() {
        List<String> all = List.of(text.split("\\."));
        return all.subList(1, all.size());
    }

    /** Whether {@code other} is this place, or somewhere inside it. */
    boolean covers(Path other) {
        return other.text.equals(text) || other.text.startsWith(text + ".");
    }

    Path in(String name) {
        return new Path(text + "." + name);
    }

    @Override
    public String toString() {
        return text;
    }
}
