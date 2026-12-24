package dev.amorphic.docker;

import dev.amorphic.addressing.Address;
import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.inventory.PlatformReport.Amounts;
import dev.amorphic.inventory.PlatformReport.Found;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** A report as a person can read it. It is made from the report alone, so it can show nothing that the report doesn't. */
final class Listing {

    private Listing() {}

    static String of(PlatformReport report) {
        StringBuilder out = new StringBuilder("computer " + name(report.covers()));
        String room = room(report);
        out.append(room.isEmpty() ? "" : ": " + room);
        for (PlatformReport.Place place : report.places()) {
            List<Found> here = report.found().stream().filter(f -> f.places().contains(place.address())).toList();
            out.append("\n  network ").append(name(place.address())).append(here.isEmpty() ? ": nothing on it" : "");
            here.forEach(f -> one(out, f, name(place.address())));
        }
        List<Found> alone = report.found().stream().filter(f -> f.places().isEmpty()).toList();
        if (!alone.isEmpty()) {
            out.append("\n  on no network");
            alone.forEach(f -> one(out, f, null));
        }
        return out.toString();
    }

    private static void one(StringBuilder out, Found f, String network) {
        out.append("\n    ").append(f.instance() != null ? f.instance() : f.name()).append(": ");
        out.append(f.running() ? taking(f.amounts().get(PlatformReport.MEMORY)) : "stopped");
        out.append("\n        made from ").append(f.image().named() != null ? f.image().named() + ", " : "")
                .append(f.image().fingerprints().stream().map(Listing::brief).collect(Collectors.joining(" and ")));
        List<String> others = f.places().stream().map(Listing::name).filter(n -> !n.equals(network)).toList();
        if (!others.isEmpty()) {
            out.append("\n        also on ").append(String.join(" and ", others));
        }
        if (f.instance() == null) {
            out.append("\n        nobody we know: it doesn't say which instance it is");
        }
    }

    private static String taking(Amounts memory) {
        String used = memory == null || memory.used() == null ? "memory in use not known" : "using " + size(memory.used());
        String allowed = memory == null ? "" : memory.allowed() != null ? ", allowed " + size(memory.allowed())
                : Boolean.TRUE.equals(memory.noLimit()) ? ", no limit" : "";
        return used + allowed;
    }

    private static String room(PlatformReport report) {
        Double processors = report.has().get(PlatformReport.PROCESSORS);
        Double memory = report.has().get(PlatformReport.MEMORY);
        return (processors == null ? "" : String.format(Locale.ROOT, "%.0f processors", processors))
                + (processors == null || memory == null ? "" : ", ") + (memory == null ? "" : size(memory) + " of memory");
    }

    /** {@code 34 MiB}, or {@code 4.87 GiB}: no more figures than anybody would read. */
    static String size(double bytes) {
        List<String> units = List.of("B", "KiB", "MiB", "GiB", "TiB");
        int unit = 0;
        while (bytes >= 1024 && unit < units.size() - 1) {
            bytes /= 1024;
            unit++;
        }
        return String.format(Locale.ROOT, unit >= 3 && bytes < 100 ? "%.2f %s" : "%.0f %s", bytes, units.get(unit));
    }

    /** As much of a fingerprint as people use, as Docker does. */
    private static String brief(String fingerprint) {
        String hash = fingerprint.substring(fingerprint.indexOf(':') + 1);
        return hash.substring(0, Math.min(12, hash.length()));
    }

    private static String name(String address) {
        return Address.parse(address).name();
    }
}
