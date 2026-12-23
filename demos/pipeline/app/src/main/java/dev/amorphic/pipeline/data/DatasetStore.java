package dev.amorphic.pipeline.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Where datasets are held, and how steps reach them: by reference, a path in the store such as
 * {@code staging/intake/2026-12-10/orders.csv}. Envelopes carry the reference, never the rows.
 *
 * <p>The shops' files arrive in the landing area, read-only; everything a step writes goes into the store. Every
 * read is a real read and every write a real write, so a pass over the data and a staged copy cost what they
 * cost. A delivered report is also an inventory item, with an id and the hash of these bytes (decision 8,
 * {@link dev.amorphic.delivery.Dataset}); staging copies are known by where they are.
 */
public final class DatasetStore {

    private final Path landing;
    private final Path root;

    /**
     * @param landing where the shops' files and the customers arrive (the demo's {@code data/})
     * @param root    where steps write: staging copies and reports
     */
    public DatasetStore(Path landing, Path root) {
        this.landing = landing;
        this.root = root;
    }

    /** Reads the dataset at {@code ref}, one whole pass over it. */
    public Read read(String ref) {
        Path file = resolve(root, ref);
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            return new Read(Table.parse(text, ref), text.length());
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the dataset " + ref, e);
        }
    }

    /** The columns of the dataset at {@code ref}, from its first line alone: not a pass over it. */
    public List<String> columns(String ref) {
        try (Stream<String> lines = Files.lines(resolve(root, ref), StandardCharsets.UTF_8)) {
            return lines.findFirst().map(l -> List.of(l.split(",", -1))).orElse(List.of());
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the dataset " + ref, e);
        }
    }

    /** The bytes of the dataset at {@code ref}, as stored: what its hash is taken over. */
    public byte[] bytes(String ref) {
        try {
            return Files.readAllBytes(resolve(root, ref));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the dataset " + ref, e);
        }
    }

    /** Writes {@code table} at {@code ref}, replacing what was there, and returns the bytes written. */
    public long write(String ref, Table table) {
        Path file = resolve(root, ref);
        byte[] bytes = table.text().getBytes(StandardCharsets.UTF_8);
        try {
            replace(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("can't write the dataset " + ref, e);
        }
        return bytes.length;
    }

    /**
     * The files that have arrived in {@code folder} of the landing area, in name order, each read whole: without any that
     * are {@link #withhold withheld}, and with those that {@link #land came later}.
     */
    public List<Landed> landed(String folder) {
        Path dir = resolve(landing, folder);
        if (!Files.isDirectory(dir)) {
            throw new IllegalArgumentException("nothing has landed in " + folder);
        }
        java.util.Map<String, Path> here = new java.util.TreeMap<>();
        for (Path from : List.of(dir, resolve(root, LANDED + folder))) {
            if (!Files.isDirectory(from)) {
                continue;
            }
            try (Stream<Path> files = Files.list(from)) {
                files.filter(p -> p.toString().endsWith(".csv")).filter(p -> !from.equals(dir)
                        || !Files.exists(resolve(root, WITHHELD + folder + "/" + p.getFileName())))
                        .forEach(p -> here.put(p.getFileName().toString(), p));
            } catch (IOException e) {
                throw new UncheckedIOException("can't read what landed in " + folder, e);
            }
        }
        List<Landed> out = new ArrayList<>();
        here.forEach((name, file) -> {
            try {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                out.add(new Landed(name, Table.parse(text, folder + "/" + name), text.length()));
            } catch (IOException e) {
                throw new UncheckedIOException("can't read what landed in " + folder, e);
            }
        });
        return out;
    }

    private static final String LANDED = "landed/";
    private static final String WITHHELD = "withheld/";

    /** Takes {@code file} of the landing area as one that hasn't come, though it is there: a late file, forced. */
    public void withhold(String file) {
        put(WITHHELD + file, "");
    }

    /** Lands {@code text} as {@code file}, after the rest of its folder came. */
    public void land(String file, String text) {
        put(LANDED + file, text);
    }

    private void put(String ref, String text) {
        Path file = resolve(root, ref);
        try {
            replace(file, text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("can't write " + ref, e);
        }
    }

    /**
     * Puts {@code bytes} at {@code file} in one move, so a reader finds what was there before or all of what is there now,
     * never part of it: the recipe on trial may write the same report while live's is being hashed.
     */
    private static void replace(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".part");
        try {
            Files.write(part, bytes);
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    /** Reference data from the landing area, such as the customers: read whole, not counted as a pass. */
    public Table reference(String name) {
        Path file = resolve(landing, name);
        try {
            return Table.parse(Files.readString(file, StandardCharsets.UTF_8), name);
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + name, e);
        }
    }

    private static Path resolve(Path base, String ref) {
        Path p = base.resolve(ref).normalize();
        if (!p.startsWith(base.normalize())) {
            throw new IllegalArgumentException("'" + ref + "' isn't in the store");
        }
        return p;
    }

    /** A dataset read: its rows and how many bytes were read. */
    public record Read(Table table, long bytes) {}

    /** One file from the landing area. */
    public record Landed(String name, Table table, long bytes) {}
}
