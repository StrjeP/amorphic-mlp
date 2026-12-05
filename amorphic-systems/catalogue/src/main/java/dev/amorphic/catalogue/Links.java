package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A catalogue's links to others (spec 05, sections 30 and 31): catalogue entries, {@code pkg:catalogue/<name>}, with a
 * {@code link} aspect saying which addresses that catalogue may also hold ({@code covers}) and who may be referred
 * there: {@code callers}, referred for any use, and {@code uses}, for which anyone is referred (spec 05, section 36).
 * With neither, everyone is. The system's own tooling is referred to every catalogue linked.
 */
final class Links {

    private Links() {}

    /** The catalogues {@code entries} link to whose covers match {@code lookup}'s address and that allow its asker. */
    static List<Address> referrals(Address self, Collection<Entry> entries, Lookup lookup) {
        List<Address> out = new ArrayList<>();
        for (Entry e : entries) {
            Aspect link = e.sort() == Aspects.Sort.CATALOGUE ? e.aspects().get(Aspects.LINK) : null;
            if (link == null || e.address().equals(self)) {
                continue;
            }
            boolean covers = false;
            for (var c : link.body().path("covers")) {
                covers |= covers(c.asText(), lookup.address());
            }
            if (covers && allows(link, lookup)) {
                out.add(e.address());
            }
        }
        return out;
    }

    /** Every catalogue {@code entries} link to: tooling's view, for the listing. */
    static List<Address> all(Address self, Collection<Entry> entries) {
        return entries.stream()
                .filter(e -> e.sort() == Aspects.Sort.CATALOGUE && e.aspects().containsKey(Aspects.LINK)
                        && !e.address().equals(self))
                .map(Entry::address).toList();
    }

    /** {@code pkg:<kind>/<name>} covers every version of that name; {@code pkg:<kind>/*}, the whole kind. */
    static boolean covers(String pattern, Address address) {
        String kind = pattern.substring(4, pattern.indexOf('/'));
        String name = pattern.substring(pattern.indexOf('/') + 1);
        return kind.equals(address.kind()) && (name.equals("*") || name.equals(address.name()));
    }

    static boolean allows(Aspect link, Lookup lookup) {
        var body = link.body();
        if (lookup.tooling() || !body.has("callers") && !body.has("uses")) {
            return true;
        }
        for (var c : body.path("callers")) {
            if (c.asText().equals(lookup.caller())) {
                return true;
            }
        }
        String use = lookup.use().name().toLowerCase(java.util.Locale.ROOT);
        for (var u : body.path("uses")) {
            if (u.asText().equals(use)) {
                return true;
            }
        }
        return false;
    }
}
