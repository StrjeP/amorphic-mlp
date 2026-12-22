package dev.amorphic.capacity;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.amorphic.delivery.Dataset;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A disk: a folder that holds no more than its size (decision 8). The files are real, and a write that doesn't fit
 * fails, as it would on a full disk. What is on it is sorted by its first folder, such as {@code orders}.
 *
 * <p>Room is counted from the files themselves, on start and again each night ({@link #recount}), and kept up with each
 * write and deletion between, so the figure is what is there, not what was meant to be.
 */
public final class Disk {

    private final Path root;
    private long size;
    private Consumer<String> onRead = ref -> {};
    /** Each file, as a reference, and its size; null until they are counted. */
    private TreeMap<Path, Long> counted;

    public Disk(Path root, long size) {
        if (size <= 0) {
            throw new IllegalArgumentException("a disk has a size; got " + size);
        }
        this.root = root.toAbsolutePath().normalize();
        this.size = size;
    }

    /** Gives the disk another size, once more storage has been bought. What is on it must still fit. */
    synchronized void resize(long size) {
        if (size < usage().used()) {
            throw new IllegalArgumentException("what is on the disk doesn't fit in " + kb(size));
        }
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
            count().put(root.relativize(file), (long) bytes.length);
        } catch (IOException e) {
            throw new UncheckedIOException("can't write " + ref, e);
        }
    }

    /** Reads {@code ref}, whole: never while it is being written again, as a version on trial may do with the same report. */
    public String read(String ref) {
        onRead.accept(ref);
        try {
            synchronized (this) {
                return Files.readString(resolve(ref), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + ref, e);
        }
    }

    /** Where the file {@code ref} is, for a program of its own to read. */
    Path file(String ref) {
        onRead.accept(ref);
        return resolve(ref);
    }

    /** Tells {@code listener} of each file read, so what is declared can be held against what is done. */
    void onRead(Consumer<String> listener) {
        this.onRead = listener;
    }

    /** The files of {@code item}, as references, in name order. */
    synchronized List<String> files(Item item) {
        return files(item.folder(), item.name());
    }

    private List<String> files(String folder, String name) {
        List<Path> files = new ArrayList<>();
        for (Path at : List.of(resolve(folder + "/" + name), resolve(folder + "/" + name + ".csv"))) {
            if (Files.exists(at)) {
                try (Stream<Path> found = Files.walk(at)) {
                    found.filter(Files::isRegularFile).forEach(files::add);
                } catch (IOException e) {
                    throw new UncheckedIOException("can't list " + folder + "/" + name, e);
                }
            }
        }
        return files.stream().map(f -> root.relativize(f).toString().replace('\\', '/')).sorted().toList();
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
                count().remove(root.relativize(file));
                Path folder = file.getParent();
                if (!folder.equals(root.resolve(item.folder())) && list(root.relativize(folder).toString()).isEmpty()) {
                    Files.delete(folder);
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't delete " + ref, e);
            }
        }
    }

    /** The item {@code name} of the kind of data {@code folder}, if it is on this disk. */
    synchronized Optional<Item> item(String folder, String name) {
        if (name.isBlank() || (folder + name).matches(".*[/\\\\].*") || name.startsWith(".") || folder.startsWith(".")) {
            return Optional.empty(); // not the name of an item
        }
        List<String> files = files(folder, name);
        return files.isEmpty() ? Optional.empty() : Optional.of(new Item(folder, name, files.size(),
                files.stream().mapToLong(f -> resolve(f).toFile().length()).sum()));
    }

    /** The hash of an item: of its files' names and contents, in name order, so it is the same wherever it is kept. */
    String hash(Item item) {
        return Dataset.hash(files(item).stream().map(f -> f + "\n" + read(f)).collect(Collectors.joining("\n")));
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
        each((ref, bytes) -> {
            Path item = ref.getNameCount() > 1 ? ref.subpath(0, 2) : ref;
            items.merge(item, new Item(item.getName(0).toString(), name(item), 1, bytes),
                    (a, b) -> new Item(a.folder(), a.name(), a.files() + b.files(), a.bytes() + b.bytes()));
        });
        return List.copyOf(items.values());
    }

    public synchronized Usage usage() {
        Map<String, Held> held = new TreeMap<>();
        each((ref, bytes) -> {
            String folder = ref.getName(0).toString();
            held.merge(folder, new Held(folder, 1, bytes),
                    (a, b) -> new Held(folder, a.files() + b.files(), a.bytes() + b.bytes()));
        });
        return new Usage(size, held.values().stream().mapToLong(Held::bytes).sum(),
                held.values().stream().sorted(Comparator.comparingLong(Held::bytes).reversed()).toList());
    }

    /** Counts the files again, in case anything else has changed them. */
    synchronized void recount() {
        counted = null;
    }

    private void each(BiConsumer<Path, Long> file) {
        count().forEach(file);
    }

    private TreeMap<Path, Long> count() {
        if (counted != null) {
            return counted;
        }
        TreeMap<Path, Long> found = new TreeMap<>();
        if (Files.isDirectory(root)) {
            try {
                Files.walkFileTree(root, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path f, BasicFileAttributes about) {
                        if (about.isRegularFile()) {
                            found.put(root.relativize(f), about.size());
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException e) {
                throw new UncheckedIOException("can't list the disk at " + root, e);
            }
        }
        counted = found;
        return counted;
    }

    private Path resolve(String ref) {
        Path p = root.resolve(ref).normalize();
        if (!p.startsWith(root) || p.equals(root)) {
            throw new IllegalArgumentException("'" + ref + "' isn't on the disk");
        }
        return p;
    }

    static String kb(long bytes) {
        return Math.round(bytes / 1000.0) + " KB";
    }
}
