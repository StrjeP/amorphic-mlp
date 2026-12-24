package dev.amorphic.lens;

import dev.amorphic.addressing.Address;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What came of looking: something seen, or nothing. */
public sealed interface View {

    /**
     * What the lens shows. It doesn't list what the lens leaves out: that is in the lens, the same for everybody, and
     * listing it here would say what there is to hide.
     *
     * @param aspects what is seen, by the name the lens gives it
     * @param missing what the purpose needs and couldn't be shown, as {@code <aspect>.<detail>}
     */
    record Through(Address item, Address lens, Instant askedAt, Map<String, Seen> aspects, List<String> missing)
            implements View {

        public Through {
            aspects = Collections.unmodifiableMap(new LinkedHashMap<>(aspects));
            missing = List.copyOf(missing);
        }

        /** Whether there is enough here for the purpose. */
        public boolean enough() {
            return missing.isEmpty();
        }
    }

    /** One aspect of what is seen, in a form of its own. */
    record Seen(Address schema, Map<String, Detail> details) {
        public Seen {
            details = Collections.unmodifiableMap(new LinkedHashMap<>(details));
        }
    }

    /**
     * Nothing is seen. The words are the same whether the item doesn't exist, the viewer is nobody to it, or no lens is
     * agreed for the purpose, since the difference would tell them something. The record says which it was.
     */
    record Nothing(String why) implements View {
        static final Nothing NO_LENS = new Nothing("there is no lens for this");
    }
}
