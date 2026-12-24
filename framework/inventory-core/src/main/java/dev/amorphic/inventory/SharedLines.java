package dev.amorphic.inventory;

import dev.amorphic.records.JsonLines;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * A record that another inventory may take over. The inventory may move from the app to a service and back, and each goes
 * on from what the other wrote. Only the one in use writes, so what is held here and what is in the file differ only after
 * a move. It is read again whenever the file's length has changed.
 */
final class SharedLines<T> {

    private final Path file;
    private final Class<T> type;
    private JsonLines<T> held;
    /** How long the file was when it was last read; -1 once something has been written, so that it is read again. */
    private long length;

    SharedLines(Path file, Class<T> type) {
        this.file = file;
        this.type = type;
        this.length = length();
        this.held = new JsonLines<>(file, type);
    }

    /** The record as it is now. */
    synchronized List<T> all() {
        long now = length();
        if (now != length) {
            held = new JsonLines<>(file, type);
            length = now;
        }
        return held.all();
    }

    /** The record to answer from: as it is now, or as last read if it can't be read. Nothing is written until it can. */
    synchronized List<T> readable() {
        try {
            return all();
        } catch (UncheckedIOException | IllegalStateException e) {
            return held.all();
        }
    }

    synchronized void write(T line) {
        JsonLines.append(file, line);
        length = -1;
    }

    private long length() {
        try {
            return Files.exists(file) ? Files.size(file) : 0;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }
}
