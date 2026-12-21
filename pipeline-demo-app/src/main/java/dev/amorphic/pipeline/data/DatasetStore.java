package dev.amorphic.pipeline.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
            Files.createDirectories(file.getParent());
            Files.write(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("can't write the dataset " + ref, e);
        }
        return bytes.length;
    }

    /** The files that arrived in {@code folder} of the landing area, in name order, each read whole. */
    public List<Landed> landed(String folder) {
        Path dir = resolve(landing, folder);
        if (!Files.isDirectory(dir)) {
            throw new IllegalArgumentException("nothing has landed in " + folder);
        }
        try (Stream<Path> files = Files.list(dir)) {
            List<Landed> out = new ArrayList<>();
            for (Path f : files.filter(p -> p.toString().endsWith(".csv")).sorted().toList()) {
                String text = Files.readString(f, StandardCharsets.UTF_8);
                out.add(new Landed(f.getFileName().toString(), Table.parse(text, folder + "/" + f.getFileName()),
                        text.length()));
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException("can't read what landed in " + folder, e);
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
