package dev.amorphic.catalogue;

/** The catalogue couldn't be reached, or what it sent couldn't be read. */
public class CatalogueUnavailableException extends RuntimeException {

    public CatalogueUnavailableException(String message) {
        super(message);
    }

    public CatalogueUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
