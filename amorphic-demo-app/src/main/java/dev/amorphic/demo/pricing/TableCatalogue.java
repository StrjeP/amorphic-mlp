package dev.amorphic.demo.pricing;

import dev.amorphic.catalogue.CatalogueSource;
import dev.amorphic.catalogue.CatalogueUnavailableException;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.RemoteCatalogue;
import dev.amorphic.inventory.Tooling;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the address table puts the catalogue (spec 05): its {@code catalogue} entry, {@code local} (or no entry) for
 * the in-process catalogue over the app's own file, {@code remote} for the catalogue service at the url. The app keeps
 * one copy ({@link CatalogueCache}); a table is checked against the catalogue it names before anything changes.
 */
public final class TableCatalogue {

    private final CatalogueCache kept;
    private final FileCatalogue local;
    private final Map<String, RemoteCatalogue> remotes = new ConcurrentHashMap<>();

    public TableCatalogue(CatalogueCache kept, FileCatalogue local) {
        this.kept = kept;
        this.local = local;
    }

    public CatalogueCache kept() {
        return kept;
    }

    /**
     * Reads the catalogue from where {@code table} puts it, without using it yet.
     *
     * @throws AddressTableException if it can't be read there
     */
    public CatalogueCache.Prepared prepare(AddressTable table) {
        AddressTable.Binding b = table.tooling(Tooling.CATALOGUE);
        CatalogueSource source = b == null || "local".equals(b.type()) ? local
                : remotes.computeIfAbsent(b.url(), url -> new RemoteCatalogue(local.address(), url));
        try {
            return kept.prepare(source);
        } catch (CatalogueUnavailableException e) {
            throw new AddressTableException("the table puts the catalogue " + source.describe()
                    + ", but it can't be read there: " + e.getMessage());
        }
    }

    public void commit(CatalogueCache.Prepared p) {
        kept.commit(p);
    }
}
