package dev.amorphic.demo;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueSource;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.demo.pricing.TableCatalogue;
import dev.amorphic.governor.CatalogueSink;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Appends an approved change, as the governor, to the catalogue it names (spec 05, section 42): the workshop, always
 * in-process, or the published catalogue wherever the live table puts it (the app's own file, or the catalogue
 * service). The in-process governor uses it directly; the governor service through {@code POST /admin/catalogue/changes}.
 */
@Component
class CatalogueWriter implements CatalogueSink {

    static final String GOVERNOR = "governor";

    private final TableCatalogue table;
    private final FileCatalogue workshop;

    CatalogueWriter(TableCatalogue table, @Qualifier("workshopCatalogue") FileCatalogue workshop) {
        this.table = table;
        this.workshop = workshop;
    }

    @Override
    public Result append(String catalogue, String entry, Map<String, JsonNode> aspects, String note) {
        Address name;
        Address at;
        try {
            name = Address.parse(catalogue);
            at = Address.parse(entry);
        } catch (IllegalArgumentException e) {
            return new Refused(e.getMessage());
        }
        CatalogueSource to = table.published();
        if (name.equals(workshop.address())) {
            to = workshop;
        } else if (!name.equals(to.address())) {
            return new Refused("no catalogue called " + catalogue + " here; there are " + to.address() + " and "
                    + workshop.address());
        }
        return switch (to.append(GOVERNOR, at, aspects, note)) {
            case FileCatalogue.Added a -> new Accepted(a.changeNumber());
            case FileCatalogue.Refused r -> new Refused(r.reason());
        };
    }
}
