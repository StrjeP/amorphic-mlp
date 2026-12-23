package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;

/**
 * A catalogue a reader asks (spec 05): in-process ({@link FileCatalogue}) or its own service
 * ({@link RemoteCatalogue}). A reader doesn't care which: both answer the same lookups at the same change, and both
 * send change events to subscribers.
 */
public interface CatalogueSource extends Lookups {

    Address address();

    /** Where it runs, for people: "in-process, from catalogue.yaml" or "remote at http://catalogue:8080". */
    String describe();

    /**
     * Subscribes {@code subscriber}, or renews its lease, and says the current change number. A lease not renewed in time
     * is dropped.
     */
    Renewal subscribe(Subscriber subscriber);

    /** Stops sending {@code subscriber} events. Best effort: the lease runs out anyway. */
    void unsubscribe(Subscriber subscriber);

    /**
     * Appends a change setting {@code aspects} of {@code entry} for {@code writer} (spec 05, sections 37 and 42), if this
     * catalogue takes changes from that writer and its rules hold. A source that takes none refuses.
     */
    default FileCatalogue.Appended append(String writer, Address entry,
            java.util.Map<String, com.fasterxml.jackson.databind.JsonNode> aspects, String note) {
        return new FileCatalogue.Refused(address() + " (" + describe() + ") takes no changes");
    }
}
