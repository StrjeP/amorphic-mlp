package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The catalogue, or a part of it, as of one change (spec 05): its entries, its policy, and the same read as a typed
 * {@link Catalogue}. The change number is that of the log's last change (section 17). The catalogue holds its whole
 * content as a copy and answers lookups from it; the listing (section 11) is the capability, version, outcome and template entries, at
 * the whole catalogue's change number.
 *
 * @param entries          the entries, or null for a copy made in memory from a typed catalogue alone
 * @param acceptUndeclared the policy, or null if the log never set it
 * @param referrals        the catalogues this one links to (pass 5)
 * @param referred         copies of those catalogues, joined into this one by a reader ({@link #joined})
 */
public record CatalogueCopy(Address address, String changeNumber, List<Entry> entries, Boolean acceptUndeclared,
        Catalogue catalogue, List<Address> referrals, List<CatalogueCopy> referred) implements Lookups {

    public CatalogueCopy {
        entries = entries == null ? null : List.copyOf(entries);
        referrals = referrals == null ? List.of() : List.copyOf(referrals);
        referred = referred == null ? List.of() : List.copyOf(referred);
    }

    public CatalogueCopy(Address address, String changeNumber, List<Entry> entries, Boolean acceptUndeclared,
            Catalogue catalogue) {
        this(address, changeNumber, entries, acceptUndeclared, catalogue,
                entries == null ? List.of() : Links.all(address, entries), null);
    }

    /** A copy of {@code entries}, read as a typed catalogue. */
    public static CatalogueCopy of(Address address, String changeNumber, List<Entry> entries, Boolean acceptUndeclared) {
        return new CatalogueCopy(address, changeNumber, entries, acceptUndeclared,
                Entries.catalogue(entries, acceptUndeclared, address.toString()));
    }

    @Override
    public Answer lookup(Lookup lookup) {
        return Answer.of(address, changeNumber, catalogue, byAddress(), lookup);
    }

    /** The capability, version, outcome and template entries, at this copy's change number. */
    @Override
    public CatalogueCopy listing() {
        List<Entry> kept = entries == null ? null : entries.stream()
                .filter(e -> e.kind() == Aspects.Kind.CAPABILITY || e.kind() == Aspects.Kind.VERSION
                        || e.kind() == Aspects.Kind.OUTCOME || e.kind() == Aspects.Kind.TEMPLATE).toList();
        return new CatalogueCopy(address, changeNumber, kept, acceptUndeclared, Catalogue.listingOf(catalogue), referrals,
                referred);
    }

    /** This copy joined with copies of the catalogues it refers to: every entry of all, typed together. */
    public CatalogueCopy joined(List<CatalogueCopy> others) {
        Catalogue all = catalogue;
        for (CatalogueCopy o : others) {
            all = Catalogue.join(all, o.catalogue());
        }
        List<CatalogueCopy> r = new java.util.ArrayList<>(referred);
        r.addAll(others);
        return new CatalogueCopy(address, changeNumber, entries, acceptUndeclared, all, referrals, r);
    }

    /** Each catalogue this copy came from, with its change number: this one, then those joined in. */
    public Map<Address, String> sources() {
        Map<Address, String> out = new LinkedHashMap<>();
        out.put(address, changeNumber);
        referred.forEach(r -> out.putAll(r.sources()));
        return out;
    }

    @Override
    public Policy policy() {
        return new Policy(address, changeNumber, catalogue.acceptsUndeclared());
    }

    private Map<Address, Entry> byAddress() {
        if (entries == null) {
            return null;
        }
        Map<Address, Entry> out = new LinkedHashMap<>();
        entries.forEach(e -> out.put(e.address(), e));
        return out;
    }

    /** The change number, shortened for people. A log position is already short. */
    public String shortChangeNumber() {
        return shorten(changeNumber);
    }

    public static String shorten(String changeNumber) {
        return changeNumber == null || changeNumber.length() <= 15 ? changeNumber : changeNumber.substring(0, 15);
    }
}
