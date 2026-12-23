package dev.amorphic.builds;

import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Somebody else's news that a library must be replaced, by a date.
 *
 * @param name    what the notice is called
 * @param affects the versions it is about, each a whole address
 * @param fixed   the version that puts it right
 * @param arrived the day it arrived
 * @param by      the day everything must be patched by
 * @param says    what is wrong, in words
 */
public record Notice(String name, List<Address> affects, Address fixed, LocalDate arrived, LocalDate by, String says) {

    public Notice {
        affects = List.copyOf(affects);
    }

    /** A build the notice is about, and the way the library got into it, the affected library last. */
    public record Exposed(Build build, List<Part> way) {
    }

    /** Those of {@code builds} that contain an affected version, in the order given. */
    public List<Exposed> exposed(Collection<Build> builds) {
        List<Exposed> exposed = new ArrayList<>();
        for (Build build : builds) {
            affects.stream()
                    .map(build::way)
                    .filter(way -> !way.isEmpty())
                    .findFirst()
                    .ifPresent(way -> exposed.add(new Exposed(build, way)));
        }
        return exposed;
    }
}
