package dev.amorphic.lens;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/**
 * One look, as it is kept: who looked, at what, for what purpose, and through which lens. It holds nothing that was seen.
 *
 * @param lens  the lens looked through, or null if there was none
 * @param cameTo {@code seen}, {@code seen, but not enough}, or why nothing was
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Looked(String schema, Instant at, String viewer, String item, String purpose, String lens, String cameTo) {

    static final String SCHEMA = "pkg:schema/look@1.0";
}
