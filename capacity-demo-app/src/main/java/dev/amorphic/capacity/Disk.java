package dev.amorphic.capacity;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * A disk: a folder that holds no more than its size (decision 8). The files are real, and a write that doesn't fit
 * fails, as it would on a full disk. What is on it is sorted by its first folder, such as {@code orders}.
 *
 * <p>Room is counted from the files themselves each time, so the figure is what is there, not what was meant to be.
 */
public final class Disk {

    private final Path root;
    private final long size;
    private Consumer<String> onRead = ref -> {};

    public Disk(Path root, long size) {
        if (size <= 0) {
            throw new IllegalArgumentException("a disk has a size; got " + size);
        }
        this.root = root.toAbsolutePath().normalize();
        this.size = size;
    }

    /** A write that didn't fit. Nothing of it was written. */
    public static final class Full extends RuntimeException {
        /** How its message starts, wherever it is quoted. */
        static final String SAYS = "the disk is full";

        Full(String ref, long needed, long free) {
            super(SAYS + ": " + ref + " needs " + kb(needed) + " and " + kb(free) + " is free");
        }
    }

    /** What one folder holds. */
    public record Held(String folder, int files, long bytes) {}

    /** How full the disk is, and with what, the largest first. */
    public record Usage(long size, long used, List<Held> held) {
        @JsonProperty
        public long free() {
            return size - used;
        }
    }

    /** Writes {@code text} at {@code ref}, replacing what was there, or fails with {@link Full} and writes nothing. */
    public synchronized void write(String ref, String text) {
        Path file = resolve(ref);
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        try {
            long replaced = Files.exists(file) ? Files.size(file) : 0;
            long free = size - usage().used();
            if (bytes.length - replaced > free) {
                throw new Full(ref, bytes.length - replaced, free);
            }
            Files.createDirectories(file.getParent());
            Files.write(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("can't write " + ref, e);
        }
    }

    public String read(String ref) {
        onRead.accept(ref);
        try {
            return Files.readString(resolve(ref), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + ref, e);
        }
    }

    /** Tells {@code listener} of each file read, so what is declared can be held against what is done. */
    void onRead(Consumer<String> listener) {
        this.onRead = listener;
    }

    /** The files of {@code item}, as references, in name order. */
    synchronized List<String> files(Item item) {
        try (Stream<Path> files = Files.walk(root.resolve(item.folder()))) {
            return files.filter(Files::isRegularFile).map(f -> root.relativize(f))
                    .filter(f -> f.getNameCount() > 1 && name(f.getName(1)).equals(item.name()))
                    .map(f -> f.toString().replace('\\', '/')).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("can't list " + item.folder() + "/" + item.name(), e);
        }
    }

    /**
     * Removes {@code item} for good: its files, and its folder once empty. Only what is on this disk can be named, and
     * whether it should go is decided before this.
     */
    synchronized void delete(Item item) {
        for (String ref : files(item)) {
            Path file = resolve(ref);
            try {
                Files.delete(file);
                Path folder = file.getParent();
                if (!folder.equals(root.resolve(item.folder())) && list(root.relativize(folder).toString()).isEmpty()) {
                    Files.delete(folder);
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't delete " + ref, e);
            }
        }
    }

    private static String name(Path item) {
        return item.getFileName().toString().replaceFirst("\\.csv$", "");
    }

    /** The files in {@code folder}, as references, in name order. */
    public List<String> list(String folder) {
        Path dir = resolve(folder);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.sorted().map(f -> folder + "/" + f.getFileName()).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("can't list " + folder, e);
        }
    }

    /** One item of data: what is directly inside a first folder, a night's files or a single file, named without its ending. */
    public record Item(String folder, String name, int files, long bytes) {}

    /** Everything on the disk, item by item. */
    public synchronized List<Item> items() {
        Map<Path, Item> items = new TreeMap<>();
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path f : files.filter(Files::isRegularFile).toList()) {
                    Path ref = root.relativize(f);
                    Path item = ref.getNameCount() > 1 ? ref.subpath(0, 2) : ref;
                    items.merge(item, new Item(item.getName(0).toString(), name(item), 1, Files.size(f)),
                            (a, b) -> new Item(a.folder(), a.name(), a.files() + b.files(), a.bytes() + b.bytes()));
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't list the disk at " + root, e);
            }
        }
        return List.copyOf(items.values());
    }

    public synchronized Usage usage() {
        Map<String, Held> held = new TreeMap<>();
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path f : files.filter(Files::isRegularFile).toList()) {
                    String folder = root.relativize(f).getName(0).toString();
                    held.merge(folder, new Held(folder, 1, Files.size(f)),
                            (a, b) -> new Held(folder, a.files() + b.files(), a.bytes() + b.bytes()));
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't measure the disk at " + root, e);
            }
        }
        return new Usage(size, held.values().stream().mapToLong(Held::bytes).sum(),
                held.values().stream().sorted(java.util.Comparator.comparingLong(Held::bytes).reversed()).toList());
    }

    private Path resolve(String ref) {
        Path p = root.resolve(ref).normalize();
        if (!p.startsWith(root) || p.equals(root)) {
            throw new IllegalArgumentException("'" + ref + "' isn't on the disk");
        }
        return p;
    }

    private static String kb(long bytes) {
        return Math.round(bytes / 1000.0) + " KB";
    }
}
