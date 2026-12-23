package dev.amorphic.builds;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A build: an artefact that runs, known by the hash of what is in it (spec 01's instance of an artefact).
 *
 * @param hash     the SHA-256 over every part's address and hash, so any change inside makes another build
 * @param code     our own code, which says what the build realises and the libraries it asks for
 * @param contains every library inside, those asked for and those they use in turn
 */
public record Build(String hash, Part code, List<Part> contains) {

    public Build {
        contains = List.copyOf(contains);
    }

    /** Reads a build from its jars: our own code, and the libraries packed with it. */
    public static Build read(Path code, List<Path> libraries) throws IOException {
        Part own = Stamp.read(code);
        List<Part> contains = new ArrayList<>();
        for (Path library : libraries) {
            contains.add(Stamp.read(library));
        }
        String all = own.address() + " " + own.hash() + "\n" + contains.stream()
                .map(part -> part.address() + " " + part.hash())
                .sorted()
                .collect(Collectors.joining("\n"));
        return new Build(Stamp.sha256(all.getBytes(StandardCharsets.UTF_8)), own, contains);
    }

    public Address realises() {
        return code.address();
    }

    /**
     * How a library got in: from one our code asks for, through those that use each other, to the library itself.
     * Empty if the build doesn't contain it. The shortest way, if there are several.
     */
    public List<Part> way(Address library) {
        List<List<Part>> ways = new ArrayList<>();
        code.uses().forEach(use -> part(use).ifPresent(part -> ways.add(List.of(part))));
        for (int i = 0; i < ways.size(); i++) {
            List<Part> way = ways.get(i);
            Part last = way.get(way.size() - 1);
            if (last.address().equals(library)) {
                return way;
            }
            for (Address use : last.uses()) {
                part(use).filter(next -> !way.contains(next)).ifPresent(next -> {
                    List<Part> longer = new ArrayList<>(way);
                    longer.add(next);
                    ways.add(longer);
                });
            }
        }
        // Inside, though nothing we know of asks for it: still inside.
        return part(library).map(List::of).orElse(List.of());
    }

    private java.util.Optional<Part> part(Address address) {
        return contains.stream().filter(part -> part.address().equals(address)).findFirst();
    }
}
